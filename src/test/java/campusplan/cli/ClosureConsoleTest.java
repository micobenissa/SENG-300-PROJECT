package campusplan.cli;

import campusplan.application.CampusPlanService;
import campusplan.domain.AppState;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.DraftEvent;
import campusplan.domain.EventStatus;
import campusplan.domain.Feature;
import campusplan.domain.Student;
import campusplan.persistence.InMemoryStorage;
import campusplan.persistence.JsonStorage;
import campusplan.persistence.Storage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static campusplan.application.scheduling.PlanFixture.*;
import static org.junit.jupiter.api.Assertions.*;

// tests for the p3 menus: room closures, flagged events, replacement previews and rescheduling history
class ClosureConsoleTest {
    // keep today at november 15 so the draft is always in the future
    private static final Clock CLOCK = Clock.fixed(LocalDate.of(2026, 11, 15).atStartOfDay(ZoneOffset.UTC).toInstant(),
            ZoneOffset.UTC);
    // a fresh folder for each test that saves a real file
    @TempDir Path directory;

    // three students and two rooms, which is enough to move an event between rooms
    private static AppState seed() {
        return state(List.of(new Student("s1", "Alex Morgan", "alex@campus.test"),
                        new Student("s2", "Blair Chen", "blair@campus.test"),
                        new Student("s3", "Casey Lane", "casey@campus.test")),
                List.of(room("R1", 6, Feature.WHITEBOARD), room("R2", 8)),
                freeAll(ids(1, 2), DAY, "09:00", "12:00"), List.of()); // only alex and blair are free that morning
    }

    // run the menu with typed answers and give back everything it printed
    private static String run(CampusPlanService service, String input) throws IOException {
        StringWriter text = new StringWriter();
        new ConsoleApp(service, new InMemoryStorage(), new StringReader(input), new PrintWriter(text)).run();
        return text.toString();
    }

    // join the answers so each one is typed on its own line
    private static String answers(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    // creates the demo draft, books room r1 at 09:00 and records accepted for alex
    private static String bookedAndAccepted() {
        return answers("4", "2", "Demo meeting", "1,2", "2026-11-16", "2026-11-16", "60", "", "2")
                + answers("7", "1", "1", "1")
                + answers("7", "2", "1", "1", "ACCEPTED");
    }

    // closes room r1 on the demo day between the two times
    private static String closeR1(String from, String until) {
        return answers("7", "7", "2", "1", "2026-11-16", from, until);
    }

    // closing the booked room should flag the event everywhere it is shown
    @Test
    void aClosureFlagsTheEventBlocksAcceptanceAndShowsOnEveryScreen() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        String out = run(service, bookedAndAccepted()
                + closeR1("09:30", "10:30")
                + answers("7", "7", "1") // list closures
                + answers("7", "7", "4") // events needing replan
                + answers("7", "4", "", "") // list all events
                + answers("7", "6", "1") // event details
                + answers("7", "2", "1", "2", "ACCEPTED") // blair tries to accept
                + answers("0", "no"));
        // the closure is added and the event gets flagged
        assertTrue(out.contains("Closed Room R1 on 2026-11-16 09:30-10:30."));
        assertTrue(out.contains("Flagged NEEDS_REPLAN: Demo meeting. Reservations and responses were kept."));
        // the flag shows on the main menu, the closure list and the replan list
        assertTrue(out.contains("NEEDS_REPLAN: 1 event overlaps a room closure. See [7]."));
        assertTrue(out.contains("1. Room R1 | 2026-11-16 09:30-10:30"));
        assertTrue(out.contains("EVENTS NEEDING REPLAN"));
        assertTrue(out.contains("Demo meeting | SCHEDULED | NEEDS_REPLAN"));
        // the details screen says which closure caused it, and nobody new can accept
        assertTrue(out.contains("Flag: NEEDS_REPLAN (Room R1 is closed 09:30-10:30)"));
        assertTrue(out.contains("Blair Chen cannot accept: Room R1 is closed for part of this event."));
        // the event is still scheduled in the same room and alex's reply is untouched
        DraftEvent event = service.state().events().getFirst();
        assertEquals(EventStatus.SCHEDULED, event.status());
        assertEquals("R1", event.roomId());
        assertEquals(AttendanceResponse.ACCEPTED, event.responses().get("s1"));
        assertEquals(AttendanceResponse.PENDING, event.responses().get("s2"));
    }

    // bad closures are refused with a clear message, and removing them clears the flag again
    @Test
    void closureMenuRejectsBadInputAndDuplicatesAndRemovingTheClosureClearsTheFlag() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        String out = run(service, bookedAndAccepted()
                + answers("7", "7", "1") // nothing recorded yet
                + answers("7", "7", "4")
                + answers("7", "7", "2", "9") // no such room
                + answers("7", "7", "2", "1", "2026-11-16", "10:00", "09:00") // ends before it starts
                + answers("7", "7", "2", "1", "2026-11-16", "09:15", "10:00") // off the half hour
                + answers("7", "7", "2", "1", "16 Nov", "09:00", "10:00") // bad date
                + closeR1("09:00", "10:00")
                + closeR1("09:00", "10:00") // exact duplicate
                + closeR1("09:30", "11:00") // overlapping is allowed
                + answers("7", "7", "2", "2", "2026-11-16", "09:00", "10:00") // room 2 has no events
                + answers("7", "7", "3", "1") // remove the first closure; the second still overlaps
                + answers("7", "7", "4")
                + answers("7", "7", "3", "1") // remove the room 2 closure, which is listed first
                + answers("7", "7", "3", "1") // remove the last one
                + answers("7", "7", "3", "1") // nothing left to remove
                + answers("7", "7", "9")
                + answers("0", "no"));
        // empty lists still print a message
        assertTrue(out.contains("No closures recorded."));
        assertTrue(out.contains("No scheduled event overlaps a closure."));
        // each bad entry gets its own error and the menu keeps going
        assertTrue(out.contains("Choose a listed room number."));
        assertTrue(out.contains("Start time must be before end time."));
        assertTrue(out.contains("Times must use 30-minute boundaries."));
        assertTrue(out.contains("Use a valid date in YYYY-MM-DD format."));
        assertTrue(out.contains("Room R1 already has a closure on 2026-11-16 09:00-10:00."));
        // overlapping closures and closures in an empty room are fine
        assertTrue(out.contains("Closed Room R1 on 2026-11-16 09:30-11:00."));
        assertTrue(out.contains("Closed Room R2 on 2026-11-16 09:00-10:00."));
        assertTrue(out.contains("No scheduled event is affected."));
        // removing works one closure at a time
        assertTrue(out.contains("Removed the closure of Room R1 on 2026-11-16 09:00-10:00."));
        assertTrue(out.contains("Removed the closure of Room R1 on 2026-11-16 09:30-11:00."));
        assertTrue(out.contains("Choose a listed closure number."));
        assertTrue(out.contains("Choose a listed option."));
        // with every closure gone the event is not flagged anymore
        assertTrue(service.closures().isEmpty());
        assertFalse(service.needsReplan(service.state().events().getFirst().id()));
    }

    // backing out of a preview changes nothing, and moving only the room keeps the replies
    @Test
    void cancellingAPreviewChangesNothingAndARoomOnlyMoveKeepsResponses() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        run(service, bookedAndAccepted() + closeR1("09:30", "10:30") + answers("0", "no"));
        // keep the state from before so we can check it is the exact same object after
        AppState before = service.state();

        String cancelled = run(service, answers("7", "8", "1", "1", "no") // preview the first alternative, then say no
                + answers("7", "8", "1", "") // look at the alternatives and keep the current plan
                + answers("0"));
        // the replacement list starts with the current plan and its flag
        assertTrue(cancelled.contains("REPLACEMENT PLANS / Demo meeting"));
        assertTrue(cancelled.contains("Current plan: Room R1 | 2026-11-16 09:00-10:00 | NEEDS_REPLAN"));
        assertTrue(cancelled.contains("1. Room R2 | 2026-11-16 09:00-10:00 | 8 seats"));
        // the preview compares the two plans and says who can come
        assertTrue(cancelled.contains("PREVIEW / Demo meeting"));
        assertTrue(cancelled.contains("Current:  Room R1 | 2026-11-16 09:00-10:00"));
        assertTrue(cancelled.contains("Proposed: Room R2 | 2026-11-16 09:00-10:00"));
        assertTrue(cancelled.contains("Can attend the proposed plan: Alex Morgan, Blair Chen"));
        assertTrue(cancelled.contains("Would lose eligibility: nobody"));
        assertTrue(cancelled.contains("Responses: kept, because only the room changes."));
        // saying no leaves the state untouched
        assertTrue(cancelled.contains("Preview cancelled. Nothing was changed."));
        assertSame(before, service.state());

        // this time confirm the move, then look at the history
        String moved = run(service, answers("7", "8", "1", "1", "yes", "7", "9", "1", "0", "no"));
        assertTrue(moved.contains("Rescheduled Demo meeting to Room R2 on 2026-11-16 09:00-10:00."));
        assertTrue(moved.contains("The time did not change, so responses were kept."));
        assertTrue(moved.contains("RESCHEDULING HISTORY / Demo meeting"));
        assertTrue(moved.contains("Room-only change, responses were kept."));
        // the event is in the new room, alex still accepted, and the flag is gone
        DraftEvent event = service.state().events().getFirst();
        assertEquals("R2", event.roomId());
        assertEquals(AttendanceResponse.ACCEPTED, event.responses().get("s1"));
        assertFalse(service.needsReplan(event.id()));
    }

    // the whole p3 demo in one go, then a restart to check everything was saved
    @Test
    void fullP3FlowCloseReplanResetHistoryUndoRedoSaveAndRestart() throws IOException {
        // start from a real file that is already in the new format
        Path file = directory.resolve("campusplan.json");
        new JsonStorage(file).save(seed());
        CampusPlanService service = new CampusPlanService(new JsonStorage(file), CLOCK);
        String out = run(service, bookedAndAccepted()
                + closeR1("09:30", "10:30")
                + answers("7", "8", "1", "2", "yes") // the second alternative starts at 09:30, so the time changes
                + answers("7", "9", "1") // rescheduling history
                + answers("7", "6", "1") // details after the move
                + answers("8") // undo the move
                + answers("7", "6", "1")
                + answers("9") // redo it
                + answers("6", "0"));
        // moving to a new time warns that alex's reply goes back to pending
        assertTrue(out.contains("2. Room R2 | 2026-11-16 09:30-10:30 | 8 seats"));
        assertTrue(out.contains("Proposed: Room R2 | 2026-11-16 09:30-10:30"));
        assertTrue(out.contains("Responses reset to PENDING: Alex Morgan (ACCEPTED)"));
        assertTrue(out.contains("Rescheduled Demo meeting to Room R2 on 2026-11-16 09:30-10:30. "
                + "Every response was reset to PENDING. The old plan is in the rescheduling history."));
        // the history keeps the old plan and the replies from before the move
        assertTrue(out.contains("1. Was: Room R1 | 2026-11-16 09:00-10:00"));
        assertTrue(out.contains("Became: Room R2 | 2026-11-16 09:30-10:30"));
        assertTrue(out.contains("Responses before the move: Alex Morgan ACCEPTED, Blair Chen PENDING"));
        assertTrue(out.contains("Responses were reset to PENDING."));
        assertTrue(out.contains("Rescheduled: 1 time (see rescheduling history)"));
        // one undo takes back the whole move
        assertTrue(out.contains("Undid: Reschedule Demo meeting to Room R2 on 2026-11-16 09:30"));
        // after the undo the old plan is back, still in the closed room
        assertTrue(out.contains("Flag: NEEDS_REPLAN (Room R1 is closed 09:30-10:30)"));
        assertTrue(out.contains("Redid: Reschedule Demo meeting to Room R2 on 2026-11-16 09:30"));
        assertTrue(out.contains("Saved."));
        assertFalse(out.contains("The original P2 file was kept")); // this file was already in the new format

        // restart: the closure, the moved plan, the reset responses and the history are all still there
        CampusPlanService reloaded = new CampusPlanService(new JsonStorage(file), CLOCK);
        assertEquals(service.state(), reloaded.state());
        DraftEvent event = reloaded.state().events().getFirst();
        assertEquals("R2", event.roomId());
        assertEquals(LocalTime.of(9, 30), event.startTime());
        assertEquals(AttendanceResponse.PENDING, event.responses().get("s1"));
        assertEquals(1, reloaded.closures().size());
        assertEquals(1, reloaded.reschedulingHistory(event.id()).size());
        assertEquals(AttendanceResponse.ACCEPTED,
                reloaded.reschedulingHistory(event.id()).getFirst().oldResponses().get("s1"));
        // the history still prints after the restart
        String second = run(reloaded, answers("7", "9", "1", "0"));
        assertTrue(second.contains("1. Was: Room R1 | 2026-11-16 09:00-10:00"));
        assertTrue(second.contains("CampusPlan | P3"));
    }

    // when every room is closed all day there is nowhere to move the event
    @Test
    void whenNoReplacementExistsTheEventCanStayFlaggedOrBeCancelled() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        // close both rooms for the whole day
        run(service, bookedAndAccepted() + closeR1("08:00", "22:00")
                + answers("7", "7", "2", "2", "2026-11-16", "08:00", "22:00", "0", "no"));
        AppState before = service.state();

        // saying no keeps the event where it is, still flagged
        String kept = run(service, answers("7", "8", "1", "no", "0"));
        assertTrue(kept.contains("No suitable time and room found."));
        assertTrue(kept.contains("rejected for room constraints"));
        assertTrue(kept.contains("The event keeps its room and time and stays flagged NEEDS_REPLAN."));
        assertTrue(kept.contains("Nothing was changed."));
        assertSame(before, service.state());

        // saying yes cancels it, which frees the room and keeps the replies
        String cancelled = run(service, answers("7", "8", "1", "yes", "0", "no"));
        assertTrue(cancelled.contains("Cancelled Demo meeting. Its room is free and its responses are kept."));
        DraftEvent event = service.state().events().getFirst();
        assertEquals(EventStatus.CANCELLED, event.status());
        assertEquals(AttendanceResponse.ACCEPTED, event.responses().get("s1"));
        // a cancelled event is not flagged anymore
        assertTrue(service.eventsNeedingReplan().isEmpty());
    }

    // only scheduled events can be moved, so a draft gets an error instead
    @Test
    void draftsAndCancelledEventsCannotBeRescheduledAndHaveNoHistory() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        String out = run(service, answers("4", "2", "Demo meeting", "1,2", "2026-11-16", "2026-11-16", "60", "", "2")
                + answers("7", "8", "1") // still a draft
                + answers("7", "9", "1")
                + answers("7", "8", "5") // no such event
                + answers("0", "no"));
        assertTrue(out.contains("Only a scheduled event can be replanned; this event is DRAFT."));
        assertTrue(out.contains("This event has not been rescheduled."));
        assertTrue(out.contains("Choose a listed event number."));
    }

    // saving an old p2 file from the menu makes one backup and says where it is
    @Test
    void savingAP2FileFromTheMenuReportsWhereTheOriginalWasKept() throws IOException {
        // copy the p2 sample so the real sample file is never changed
        Path file = directory.resolve("campusplan.json");
        Files.copy(Path.of("sample-data", "p2-sample.json"), file);
        byte[] original = Files.readAllBytes(file);
        CampusPlanService service = new CampusPlanService(new JsonStorage(file), CLOCK);
        // add one closure, then save twice
        String out = run(service, answers("7", "7", "2", "1", "2026-10-24", "12:00", "13:00", "6", "6", "0"));
        Path backup = directory.resolve("campusplan.json" + JsonStorage.BACKUP_SUFFIX);
        assertTrue(out.contains("Flagged NEEDS_REPLAN: Project planning."));
        assertTrue(out.contains("The original P2 file was kept as " + backup + "."));
        // the second save in the same session has nothing left to back up
        assertEquals(2, out.split("Saved\\.", -1).length - 1);
        assertEquals(1, out.split("The original P2 file was kept", -1).length - 1);
        // the backup is an exact copy of the old file, and the closure was saved
        assertArrayEquals(original, Files.readAllBytes(backup));
        assertEquals(1, new CampusPlanService(new JsonStorage(file), CLOCK).closures().size());
    }
}
