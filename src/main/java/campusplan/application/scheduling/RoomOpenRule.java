package campusplan.application.scheduling;

import java.util.Optional;

/**
 * Scheduling rule that checks the room is not closed at the proposed time (CR-01).
 *
 * This is the 5th rule in the strategy pattern.
 *  If a closure overlaps any part of the candidate's time, 
 * the candidate gets rejected. Overlapping closures act as one big closure, since any of
 * them blocking the time is enough to reject it.
 */
public final class RoomOpenRule implements CandidateRule {

    /**
     * The name of this rule used in the rejection counts and messages.
     *
     * @return "room closure"
     */
    @Override
    public String name() {
        return "room closure";
    }

    /**
     * What kind of rule this is.
     *
     * @return Kind.ROOM
     */
    @Override
    public Kind kind() {
        return Kind.ROOM;
    }

    /**
     * Checks one candidate room and time against the room closures.
     *
     * @param candidate the room, date and time being tried
     * @param context the current state and the event being planned
     * @return the reason it's rejected or empty if the room is open
     */
    @Override // names the first closure that overlaps so the organizer can see why the room is out
    public Optional<String> check(Candidate candidate, PlanningContext context) {
        return context.state().closures().stream()
                .filter(closure -> closure.overlaps(candidate.room().id(), candidate.date(), candidate.start(), candidate.end()))
                .findFirst()
                .map(closure -> candidate.room().name() + " is closed " + closure.start() + "-" + closure.end());
    }
}