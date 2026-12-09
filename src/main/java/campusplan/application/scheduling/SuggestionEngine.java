package campusplan.application.scheduling;

import campusplan.domain.AppState;
import campusplan.domain.DraftEvent;
import campusplan.domain.Room;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

// comes up with possible times and rooms for an event, throws out the ones that don't work, ranks what's left (FR-04).
public final class SuggestionEngine {
    // candidate rooms are every 30 min start in event's date window and room's opening hours. then we iterate through CandidateRules
    // ranked (first to last) by eligible count, date + time, unused seats (room capacity - # of invitees), room ID.

    public static final int MAX_SUGGESTIONS = 5; // most suggestions a search will return
    private static final LocalTime OPENS = LocalTime.of(8, 0); // earliest an event can start
    private static final LocalTime CLOSES = LocalTime.of(22, 0); // latest an event can end

    private final List<CandidateRule> rules; //the rules to apply

    // engine based on rules to apply and the order they should be run
    public SuggestionEngine(List<CandidateRule> rules) {
        this.rules = List.copyOf(rules); // copy to ensure that changes don't affect engine
    }

    // builds engine based on standard set of rules (room rules come before attendance rules)
    public static SuggestionEngine standard() {
        return new SuggestionEngine(List.of(new RoomCapacityRule(), new RoomFeaturesRule(),
                new RoomFreeRule(), new RoomOpenRule(), new MinimumAttendanceRule()));
    }

    /**
     * Looks for the best rooms and times for an event.
     * A normal search doesn't skip anything, so it passes a test that is always false.
     *
     * @param state the current app state
     * @param event the event being planned
     * @return the top suggestions and the rejection counts
     */
    public SuggestionResult suggest(AppState state, DraftEvent event) {
        return suggest(state, event, candidate -> false);
    }

    /**
     * Looks for other rooms and times for an event that is already scheduled (CR-02),
     * for example when its room gets closed.
     *
     * @param state the current app state
     * @param event the scheduled event to find a new plan for
     * @return other rooms and times, ranked the same way as normal suggestions
     * @throws IllegalArgumentException if the event isn't scheduled yet
     */
    public SuggestionResult suggestReplacements(AppState state, DraftEvent event) {
        // only a scheduled event has a current room and time to move away from
        if (!event.isScheduled()) {
            throw new IllegalArgumentException("Only a scheduled event can be replanned.");
        }
        // skip the candidate that matches the current room, date and start time
        return suggest(state, event, candidate -> candidate.room().id().equals(event.roomId())
                && candidate.date().equals(event.scheduledDate()) && candidate.start().equals(event.startTime()));
    }

    /**
     * The search. Both suggest and suggestReplacements use this so the rules,
     * counting and ranking are only written once.
     *
     * @param state the current app state
     * @param event the event being planned
     * @param skipped returns true for a candidate that should be left out completely
     * (used to leave out the plan an event already has)
     * @return the top suggestions and the rejection counts
     */
    private SuggestionResult suggest(AppState state, DraftEvent event, Predicate<Candidate> skipped) {
        PlanningContext context = new PlanningContext(state, event);

        // start all rules at 0 so we list all the rules (including the ones that don't reject anything)
        Map<String, Integer> byRule = new LinkedHashMap<>();
        rules.forEach(rule -> byRule.put(rule.name(), 0));

        // initializing variables
        int considered = 0;
        int room = 0;
        int attendance = 0;
        List<Suggestion> valid = new ArrayList<>();

        // going through each room, every day in the event window, and every possible start time
        for (Room candidateRoom : state.rooms()) {
            for (LocalDate date = event.startDate(); !date.isAfter(event.endDate()); date = date.plusDays(1)) {
                // stop offering start times once event begins to run past the closing time
                for (LocalTime start = OPENS; !start.plusMinutes(event.durationMinutes()).isAfter(CLOSES); start = start.plusMinutes(30)) {
                    Candidate candidate = new Candidate(candidateRoom, date, start, start.plusMinutes(event.durationMinutes()));
                    // leave out the candidate completely,
                    // because the plan the event already has isn't a real alternative
                    if (skipped.test(candidate)) {
                        continue;
                    }
                    considered++;

                    // find first rule (if any) that rejects the candidate
                    CandidateRule failed = firstFailure(candidate, context).map(Failure::rule).orElse(null);
                    if (failed == null) { // if null, that means it passed every rule so it could work
                        valid.add(suggestion(candidate, context));
                    } else {
                        byRule.merge(failed.name(), 1, Integer::sum); // keeping track of rejection (count, rule, category)
                        if (failed.kind() == CandidateRule.Kind.ROOM) {
                            room++;
                        } else {
                            attendance++;
                        }
                    }
                }
            }
        }
        // best first, then keep only top few
        valid.sort(RANKING);
        return new SuggestionResult(List.copyOf(valid.subList(0, Math.min(MAX_SUGGESTIONS, valid.size()))),
                considered, room, attendance, Map.copyOf(byRule));
    }

    // checking one specific candidate and says why its rejected if it is
    public Optional<String> rejection(AppState state, DraftEvent event, Candidate candidate) {
        return firstFailure(candidate, new PlanningContext(state, event)).map(Failure::reason);
    }

    // runs a candidate through the rules (in order) and stops at first one that rejects
    private Optional<Failure> firstFailure(Candidate candidate, PlanningContext context) {
        for (CandidateRule rule : rules) {
            Optional<String> reason = rule.check(candidate, context);
            if (reason.isPresent()) {
                return Optional.of(new Failure(rule, reason.get()));
            }
        }
        return Optional.empty();
    }

    // turns valid candidate into a full suggestion with more details (who can/can't come)
    private Suggestion suggestion(Candidate candidate, PlanningContext context) {
        PlanningContext.Attendance attendance = context.attendance(candidate.date(), candidate.start(), candidate.end());
        int invitees = context.event().inviteeIds().size();
        return new Suggestion(candidate, attendance.eligible(), attendance.ineligible(), invitees, candidate.room().capacity() - invitees);
    }

    // rule that rejected a candidate with an explanation
    private record Failure(CandidateRule rule, String reason) { }

    // ranking order for suggestions, with each step only mattering if the step before is a tie.
    // room id at the end guarantees order is always the same
    private static final Comparator<Suggestion> RANKING = Comparator
            .comparingInt(Suggestion::eligibleCount).reversed()
            .thenComparing((Suggestion s) -> s.candidate().date())
            .thenComparing(s -> s.candidate().start())
            .thenComparingInt(Suggestion::unusedSeats)
            .thenComparing(s -> s.candidate().room().id());
}