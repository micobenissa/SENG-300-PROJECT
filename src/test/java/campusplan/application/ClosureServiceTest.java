package campusplan.application;

import campusplan.domain.AppState;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.DraftEvent;
import campusplan.domain.EventStatus;
import campusplan.domain.Feature;
import campusplan.domain.RoomClosure;
import campusplan.persistence.InMemoryStorage;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static campusplan.application.scheduling.PlanFixture.*;
import static org.junit.jupiter.api.Assertions.*;

/** Room closures and the events they affect (FR-09, CR-01). */
class ClosureServiceTest {
    private static final LocalTime NINE = LocalTime.of(9, 0);
    private static final LocalTime TEN = LocalTime.of(10, 0);
    private static final LocalTime ELEVEN = LocalTime.of(11, 0);
    private static final Clock CLOCK = Clock.fixed(LocalDate.of(2026, 11, 15).atStartOfDay(ZoneOffset.UTC).toInstant(),
            ZoneOffset.UTC);

    /** Six students, rooms R1 (6 seats) and R2 (8 seats); students 1-5 are free 09:00-12:00. */
    private CampusPlanService service() throws IOException {
        AppState state = state(students(6), List.of(room("R1", 6, Feature.WHITEBOARD), room("R2", 8)),
                freeAll(ids(1, 5), DAY, "09:00", "12:00"), List.of());
        return new CampusPlanService(new InMemoryStorage(state), CLOCK);
    }

    private DraftEvent book(CampusPlanService service, String title, String room, LocalTime start) {
        DraftEvent draft = service.createDraft(title, ids(1, 6), DAY, DAY, 60, Set.of(), 4);
        return service.confirmSuggestion(draft.id(), room, DAY, start);
    }

    @Test
    void aClosureFlagsTheOverlappingEventAndKeepsItsReservationAndResponses() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        service.recordResponse(event.id(), "s2", AttendanceResponse.DECLINED);
        DraftEvent before = service.event(event.id());
        assertFalse(service.needsReplan(event.id()));

        RoomClosure closure = service.addClosure("R1", DAY, LocalTime.of(9, 30), ELEVEN);

        assertEquals(List.of(closure), service.closures());
        // the event is the same record: still SCHEDULED, same room, same time, same responses
        assertEquals(before, service.event(event.id()));
        assertEquals(EventStatus.SCHEDULED, service.event(event.id()).status());
        assertTrue(service.needsReplan(event.id()));
        assertEquals(List.of(closure), service.closuresAffecting(event.id()));
        assertEquals(List.of(event.id()), service.eventsNeedingReplan().stream().map(DraftEvent::id).toList());
    }

    @Test
    void anEventThatOnlyTouchesAClosureOrUsesAnotherRoomIsNotFlagged() throws IOException {
        CampusPlanService service = service();
        DraftEvent inR1 = book(service, "In R1", "R1", NINE);
        DraftEvent inR2 = book(service, "In R2", "R2", TEN);
        service.addClosure("R1", DAY, TEN, ELEVEN); // starts exactly when the R1 event ends
        assertFalse(service.needsReplan(inR1.id()));
        assertFalse(service.needsReplan(inR2.id()));
        assertTrue(service.eventsNeedingReplan().isEmpty());
    }

    @Test
    void aDuplicateClosureIsRejectedAndAnOverlappingOneIsKept() throws IOException {
        CampusPlanService service = service();
        service.addClosure("R1", DAY, NINE, ELEVEN);
        AppState before = service.state();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.addClosure("R1", DAY, NINE, ELEVEN));
        assertTrue(error.getMessage().contains("already has a closure"));
        assertSame(before, service.state());

        service.addClosure("R1", DAY, TEN, LocalTime.NOON); // overlaps the first one, which is fine
        service.addClosure("R2", DAY, NINE, ELEVEN); // same time in another room is a different closure
        assertEquals(3, service.closures().size());
    }

    @Test
    void invalidClosuresChangeNothingAndDoNotEnterHistory() throws IOException {
        CampusPlanService service = service();
        AppState before = service.state();
        assertThrows(IllegalArgumentException.class, () -> service.addClosure("R9", DAY, NINE, TEN));
        assertThrows(IllegalArgumentException.class, () -> service.addClosure("R1", DAY, TEN, NINE));
        assertThrows(IllegalArgumentException.class, () -> service.addClosure("R1", DAY, NINE, NINE));
        assertThrows(IllegalArgumentException.class, () -> service.addClosure("R1", DAY, LocalTime.of(7, 0), NINE));
        assertThrows(IllegalArgumentException.class, () -> service.addClosure("R1", DAY, LocalTime.of(9, 15), TEN));
        assertThrows(IllegalArgumentException.class, () -> service.addClosure("R1", null, NINE, TEN));
        assertThrows(IllegalArgumentException.class, () -> service.removeClosure("missing"));
        assertSame(before, service.state());
        assertFalse(service.canUndo());
    }

    @Test
    void theFlagClearsOnlyWhenTheLastOverlappingClosureIsRemoved() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        RoomClosure first = service.addClosure("R1", DAY, NINE, TEN);
        RoomClosure second = service.addClosure("R1", DAY, LocalTime.of(9, 30), ELEVEN);
        assertEquals(2, service.closuresAffecting(event.id()).size());

        service.removeClosure(first.id());
        assertTrue(service.needsReplan(event.id())); // the second closure still covers 09:30-10:00
        service.removeClosure(second.id());
        assertFalse(service.needsReplan(event.id()));
        assertTrue(service.closures().isEmpty());
        assertEquals(EventStatus.SCHEDULED, service.event(event.id()).status());
    }

    @Test
    void aClosedRoomIsNotSuggestedAndCannotBeBooked() throws IOException {
        CampusPlanService service = service();
        service.addClosure("R1", DAY, NINE, LocalTime.NOON);
        DraftEvent draft = service.createDraft("Study", ids(1, 6), DAY, DAY, 60, Set.of(), 4);
        assertTrue(service.suggestions(draft.id()).suggestions().stream()
                .allMatch(suggestion -> suggestion.candidate().room().id().equals("R2")));

        AppState before = service.state();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.confirmSuggestion(draft.id(), "R1", DAY, NINE));
        assertTrue(error.getMessage().contains("is closed"));
        assertSame(before, service.state());
        assertEquals(EventStatus.DRAFT, service.event(draft.id()).status());
    }

    @Test
    void aSuggestionGoesStaleWhenItsRoomIsClosedBeforeConfirmation() throws IOException {
        CampusPlanService service = service();
        DraftEvent draft = service.createDraft("Study", ids(1, 6), DAY, DAY, 60, Set.of(), 4);
        assertEquals("R1", service.suggestions(draft.id()).suggestions().getFirst().candidate().room().id());
        service.addClosure("R1", DAY, NINE, TEN);
        assertThrows(IllegalArgumentException.class, () -> service.confirmSuggestion(draft.id(), "R1", DAY, NINE));
        assertEquals(EventStatus.DRAFT, service.event(draft.id()).status());
    }

    @Test
    void aClosureBlocksNewAcceptancesButNotDeclinesAndKeepsExistingAcceptances() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        service.addClosure("R1", DAY, NINE, TEN);

        AppState before = service.state();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.recordResponse(event.id(), "s2", AttendanceResponse.ACCEPTED));
        assertTrue(error.getMessage().contains("is closed"));
        assertSame(before, service.state());
        // the acceptance recorded before the closure is still a commitment
        assertEquals(AttendanceResponse.ACCEPTED, service.event(event.id()).responses().get("s1"));

        service.recordResponse(event.id(), "s2", AttendanceResponse.DECLINED);
        service.recordResponse(event.id(), "s1", AttendanceResponse.PENDING);
        assertEquals(AttendanceResponse.DECLINED, service.event(event.id()).responses().get("s2"));
        assertEquals(AttendanceResponse.PENDING, service.event(event.id()).responses().get("s1"));
    }

    @Test
    void acceptingWorksAgainOnceTheClosureIsRemoved() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        RoomClosure closure = service.addClosure("R1", DAY, NINE, TEN);
        assertThrows(IllegalArgumentException.class,
                () -> service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED));
        service.removeClosure(closure.id());
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        assertEquals(AttendanceResponse.ACCEPTED, service.event(event.id()).responses().get("s1"));
    }

    @Test
    void aFlaggedEventStillHoldsItsRoomAndItsAcceptedCommitments() throws IOException {
        CampusPlanService service = service();
        DraftEvent flagged = book(service, "Flagged", "R1", NINE);
        service.recordResponse(flagged.id(), "s1", AttendanceResponse.ACCEPTED);
        service.addClosure("R1", DAY, LocalTime.of(9, 30), TEN);

        // s1 is still committed 09:00-10:00, so they cannot accept another event at that time
        DraftEvent other = book(service, "Other", "R2", NINE);
        assertThrows(IllegalArgumentException.class,
                () -> service.recordResponse(other.id(), "s1", AttendanceResponse.ACCEPTED));
        // and R1 09:00 is still reserved by the flagged event
        DraftEvent third = service.createDraft("Third", ids(1, 6), DAY, DAY, 30, Set.of(), 4);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.confirmSuggestion(third.id(), "R1", DAY, NINE));
        assertTrue(error.getMessage().contains("reserved"));
    }

    @Test
    void cancellingAFlaggedEventClearsItsFlagAndReservationAndKeepsTheClosure() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        service.addClosure("R1", DAY, NINE, TEN);
        service.cancelEvent(event.id(), true);
        assertFalse(service.needsReplan(event.id()));
        assertTrue(service.eventsNeedingReplan().isEmpty());
        assertEquals(1, service.closures().size());
        assertEquals(AttendanceResponse.ACCEPTED, service.event(event.id()).responses().get("s1"));
    }

    @Test
    void closuresAreListedByDateThenTime() throws IOException {
        CampusPlanService service = service();
        RoomClosure late = service.addClosure("R1", DAY.plusDays(1), NINE, TEN);
        RoomClosure noon = service.addClosure("R2", DAY, LocalTime.NOON, LocalTime.of(13, 0));
        RoomClosure early = service.addClosure("R1", DAY, NINE, TEN);
        assertEquals(List.of(early, noon, late), service.closures());
    }

    @Test
    void addingAndRemovingAClosureCanBeUndoneAndRedone() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        RoomClosure closure = service.addClosure("R1", DAY, NINE, TEN);
        assertTrue(service.needsReplan(event.id()));

        assertTrue(service.undo().startsWith("Close Room R1"));
        assertTrue(service.closures().isEmpty());
        assertFalse(service.needsReplan(event.id()));
        service.redo();
        assertEquals(List.of(closure), service.closures()); // the same closure, with the same ID
        assertTrue(service.needsReplan(event.id()));

        service.removeClosure(closure.id());
        assertFalse(service.needsReplan(event.id()));
        assertTrue(service.undo().startsWith("Reopen Room R1"));
        assertTrue(service.needsReplan(event.id()));
    }
}
