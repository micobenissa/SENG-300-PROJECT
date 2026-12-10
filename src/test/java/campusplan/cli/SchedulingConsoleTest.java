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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static campusplan.application.scheduling.PlanFixture.*;
import static org.junit.jupiter.api.Assertions.*;

class SchedulingConsoleTest {
    // keep today at november 15 so the draft is always in the future
    private static final Clock CLOCK = Clock.fixed(LocalDate.of(2026, 11, 15).atStartOfDay(ZoneOffset.UTC).toInstant(),
            ZoneOffset.UTC);
    @TempDir Path directory;

    private static AppState seed() {
        return state(List.of(new Student("s1", "Alex Morgan", "alex@campus.test"),
                        new Student("s2", "Blair Chen", "blair@campus.test"),
                        new Student("s3", "Casey Lane", "casey@campus.test")),
                List.of(room("R1", 6, Feature.WHITEBOARD), room("R2", 8)),
                freeAll(ids(1, 2), DAY, "09:00", "12:00"), List.of()); // only alex and blair are free that morning
    }

    private static String run(CampusPlanService service, Storage sample, String input) throws IOException {
        StringWriter text = new StringWriter();
        // read our answers and write the replies into text
        new ConsoleApp(service, sample, new StringReader(input), new PrintWriter(text)).run();
        return text.toString();
    }

    private static String answers(String... lines) {
        return String.join("\n", lines) + "\n"; // a blank answer still gets its own line
    }

    private static String demoDraft(int minimumAttendance) {
        return answers("4", "2", "Demo meeting", "1,2", // open drafts and invite alex and blair
                "2026-11-16", "2026-11-16", "60",
                "", Integer.toString(minimumAttendance)); // no special room features, then the minimum
    }

    @Test
    void demoLoadCreateDraftRejectBadInputSaveRestartAndTheDraftIsStillThere() throws IOException {
        Path file = directory.resolve("campusplan.json");
        Storage sample = new InMemoryStorage(seed());
        CampusPlanService first = new CampusPlanService(new JsonStorage(file), CLOCK);
        String firstRun = run(first, sample, answers("5")
                + demoDraft(1) // one is too low for a two person meeting
                + demoDraft(2)
                + answers("6", "0"));
        assertTrue(firstRun.contains("Sample data loaded."));
        // only the second draft should make it into the save file
        assertTrue(firstRun.contains("Minimum attendance must be 2 through the invitee count."));
        assertEquals(1, first.state().events().size());
        assertTrue(firstRun.contains("Draft created:"));
        assertTrue(firstRun.contains("Saved."));

        // reopen the same file like someone starting the app again
        CampusPlanService second = new CampusPlanService(new JsonStorage(file), CLOCK);
        String secondRun = run(second, sample, answers("4", "1", "0"));
        assertEquals(first.state(), second.state());
        assertTrue(secondRun.contains("Demo meeting | DRAFT"));
        assertTrue(secondRun.contains("1 events"));
    }

    @Test
    void badMinimumAttendanceChangesNothingAtAll() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        AppState before = service.state();
        String out = run(service, new InMemoryStorage(), demoDraft(1) // one is below the minimum of two
                + demoDraft(3) // three is more than the two people invited
                + answers("0"));
        assertEquals(2, out.split("Minimum attendance must be 2 through the invitee count.", -1).length - 1);
        assertSame(before, service.state());
        assertFalse(out.contains("Unsaved changes"));
    }

    @Test
    void fullP2FlowSuggestBookRespondListExportUndoRedoSaveAndRestart() throws IOException {
        Path file = directory.resolve("campusplan.json");
        Path roster = directory.resolve("exports").resolve("roster.csv");
        new JsonStorage(file).save(seed());
        CampusPlanService service = new CampusPlanService(new JsonStorage(file), CLOCK);
        String out = run(service, new InMemoryStorage(), demoDraft(2)
                + answers("7", "1", "1", "1") // ask for suggestions and book the first one for event one
                + answers("7", "2", "1", "1", "accepted") // record alex's reply in lowercase
                + answers("7", "6", "1")
                + answers("7", "4", "", "") // list all events with both filters blank
                + answers("7", "5", "1", roster.toString())
                + answers("8", "9", "6", "0")); // undo the reply, redo it, save and exit
        assertTrue(out.contains("SUGGESTIONS / Demo meeting"));
        assertTrue(out.contains("Room R1 | 2026-11-16 09:00-10:00 | 6 seats"));
        assertTrue(out.contains("2 of 2 invitees are available, all room requirements are met."));
        assertTrue(out.contains("Can attend: Alex Morgan, Blair Chen"));
        assertTrue(out.contains("Scheduled Demo meeting in Room R1 on 2026-11-16 09:00-10:00"));
        // both can come but only alex has replied
        assertTrue(out.contains("Recorded ACCEPTED for Alex Morgan."));
        assertTrue(out.contains("Responses: 1 accepted, 0 declined, 1 pending"));
        assertTrue(out.contains("Eligible to attend: 2 of 2 (Alex Morgan, Blair Chen)"));
        assertTrue(out.contains("Demo meeting | SCHEDULED"));
        // the export should leave alex's reply as the last change
        String csv = Files.readString(roster, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("student_id,name,email,response\r\n"));
        assertTrue(csv.contains("s1,Alex Morgan,alex@campus.test,ACCEPTED"));
        assertTrue(out.contains("Undid: Record ACCEPTED for Alex Morgan at Demo meeting"));
        assertTrue(out.contains("Redid: Record ACCEPTED for Alex Morgan at Demo meeting"));
        assertTrue(out.contains("Saved."));

        // open the saved booking again after the menu has closed
        DraftEvent reloaded = new CampusPlanService(new JsonStorage(file), CLOCK).state().events().getFirst();
        assertEquals(EventStatus.SCHEDULED, reloaded.status());
        assertEquals("R1", reloaded.roomId());
        assertEquals(LocalTime.of(9, 0), reloaded.startTime());
        assertEquals(AttendanceResponse.ACCEPTED, reloaded.responses().get("s1"));
    }

    @Test
    void rejectedAcceptanceChangesNothingAndTheMenuReportsWhy() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        String out = run(service, new InMemoryStorage(), answers("4", "2",
                "Three people", "1,2,3",
                "2026-11-16", "2026-11-16", "60", "", "2", // only two out of three need to be free
                "7", "1", "1", "1"));
        // casey's missing availablity still leaves two people free
        assertTrue(out.contains("Scheduled Three people"));
        AppState booked = service.state();
        String second = run(service, new InMemoryStorage(), answers("7", "2",
                "1", "3", "accepted", "0")); // pick casey on event one, accept, then exit
        assertTrue(second.contains("Casey Lane cannot accept: not available for the whole time."));
        assertSame(booked, service.state());
    }

    @Test
    void cancellationNeedsAYesAndDecliningChangesNothing() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        run(service, new InMemoryStorage(), demoDraft(2)
                + answers("7", "1", "1", "1", "6", "0")); // book the first slot, save and exit
        AppState scheduled = service.state();
        String declined = run(service, new InMemoryStorage(), answers("7", "3",
                "1", "no", "0")); // choose the meeting, decline and exit
        assertTrue(declined.contains("Cancellation declined. Nothing was changed."));
        assertSame(scheduled, service.state());
        String cancelled = run(service, new InMemoryStorage(), answers("7", "3",
                "1", "yes", "6", "0")); // confirm this time, save and exit
        assertTrue(cancelled.contains("Cancelled Demo meeting. Its room is free and its responses are kept."));
        assertEquals(EventStatus.CANCELLED, service.state().events().getFirst().status());
    }

    @Test
    void undoAndRedoWithNothingToDoShowAnErrorAndMenuHints() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        String out = run(service, new InMemoryStorage(), answers("8", "9", "0")); // try undo, then redo, then exit
        assertTrue(out.contains("Nothing to undo"));
        assertTrue(out.contains("Error: Nothing to undo."));
        assertTrue(out.contains("Error: Nothing to redo."));
        assertTrue(out.contains("CampusPlan | P3"));
    }

    @Test
    void noResultDraftShowsTheRejectionReport() throws IOException {
        // keep the rooms but take away every student's free time
        AppState nobody = state(seed().students(), seed().rooms(), List.of(), List.of());
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(nobody), CLOCK);
        String out = run(service, new InMemoryStorage(), demoDraft(2)
                + answers("7", "1", "1", "6", "0")); // request suggestions for it, save and exit
        assertTrue(out.contains("No suitable time and room found."));
        assertTrue(out.contains("0 rejected for room constraints and 54 for insufficient eligible attendance."));
    }

    @Test
    void listingFiltersAndInvalidInputsAreHandled() throws IOException {
        CampusPlanService service = new CampusPlanService(new InMemoryStorage(seed()), CLOCK);
        String out = run(service, new InMemoryStorage(), demoDraft(2)
                + answers("7", "4", "SCHEDULED", "")
                + answers("7", "4", "bogus", "") // bad status, then a blank main menu choice
                + answers("7", "4", "", "not-a-date")
                + answers("7", "2", "1") // try replying to a draft
                + answers("7", "9", "6", "0")); // bad submenu choice, then save and exit
        assertTrue(out.contains("No events match."));
        assertTrue(out.contains("Status must be DRAFT, SCHEDULED or CANCELLED."));
        assertTrue(out.contains("Use a valid date in YYYY-MM-DD format."));
        assertTrue(out.contains("Responses can only be recorded for a scheduled event."));
        assertTrue(out.contains("Choose a listed option."));
    }
}
