package campusplan.application;

import campusplan.application.scheduling.SuggestionResult;
import campusplan.domain.AppState;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.Availability;
import campusplan.domain.DraftEvent;
import campusplan.domain.EventStatus;
import campusplan.domain.Feature;
import campusplan.domain.RescheduleRecord;
import campusplan.domain.Student;
import campusplan.persistence.InMemoryStorage;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static campusplan.application.scheduling.PlanFixture.*;
import static org.junit.jupiter.api.Assertions.*;

/** Previewing and confirming a replacement plan, its history and undo (FR-10, CR-02). */
class ReplacementServiceTest {
    private static final LocalTime NINE = LocalTime.of(9, 0);
    private static final LocalTime TEN = LocalTime.of(10, 0);
    private static final LocalTime ELEVEN = LocalTime.of(11, 0);
    private static final Clock CLOCK = Clock.fixed(LocalDate.of(2026, 11, 15).atStartOfDay(ZoneOffset.UTC).toInstant(),
            ZoneOffset.UTC);

    /**
     * Six students, rooms R1 (6 seats, whiteboard) and R2 (8 seats). Student 1 is free 09:00-10:00 only,
     * students 2-5 are free 09:00-12:00 and student 6 has no availability.
     */
    private CampusPlanService service() throws IOException {
        List<Availability> availability = new ArrayList<>(freeAll(ids(2, 5), DAY, "09:00", "12:00"));
        availability.add(free("s1", DAY, "09:00", "10:00"));
        AppState state = state(students(6), List.of(room("R1", 6, Feature.WHITEBOARD), room("R2", 8)),
                availability, List.of());
        return new CampusPlanService(new InMemoryStorage(state), CLOCK);
    }

    private DraftEvent book(CampusPlanService service, String title, String room, LocalTime start, Feature... features) {
        DraftEvent draft = service.createDraft(title, ids(1, 6), DAY, DAY, 60,
                features.length == 0 ? Set.of() : Set.of(features), 3);
        return service.confirmSuggestion(draft.id(), room, DAY, start);
    }

    private static List<String> idsOf(List<Student> students) {
        return students.stream().map(Student::id).toList();
    }

    // ------------------------------------------------------------------ alternatives

    @Test
    void alternativesUseTheOriginalConstraintsAndLeaveOutTheCurrentPlan() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE, Feature.WHITEBOARD);
        SuggestionResult result = service.replacementSuggestions(event.id());
        assertFalse(result.isEmpty());
        // only R1 has a whiteboard, so every alternative is R1 at another time
        assertTrue(result.suggestions().stream().allMatch(s -> s.candidate().room().id().equals("R1")));
        assertTrue(result.suggestions().stream().noneMatch(s -> s.candidate().start().equals(NINE)));
        assertTrue(result.suggestions().stream().allMatch(s -> s.candidate().date().equals(DAY)
                && s.candidate().end().equals(s.candidate().start().plusMinutes(60))));
        // asking for alternatives is read-only
        assertEquals(event, service.event(event.id()));
    }

    @Test
    void otherReservationsAndOtherAcceptancesStillCountAgainstAnAlternative() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        DraftEvent other = book(service, "Other", "R2", TEN);
        service.recordResponse(other.id(), "s2", AttendanceResponse.ACCEPTED);
        service.recordResponse(other.id(), "s3", AttendanceResponse.ACCEPTED);
        service.recordResponse(other.id(), "s4", AttendanceResponse.ACCEPTED);

        // R2 at 10:00 is taken by the other event
        IllegalArgumentException reserved = assertThrows(IllegalArgumentException.class,
                () -> service.previewReplacement(event.id(), "R2", DAY, TEN));
        assertTrue(reserved.getMessage().contains("reserved"));
        // R1 at 10:00 is free, but only s5 can attend: s1 is not available and s2-s4 accepted the other event
        IllegalArgumentException attendance = assertThrows(IllegalArgumentException.class,
                () -> service.previewReplacement(event.id(), "R1", DAY, TEN));
        assertTrue(attendance.getMessage().contains("only 1 eligible, minimum is 3"));
    }

    @Test
    void whenNothingQualifiesTheReportExplainsWhyAndTheEventStaysFlaggedUntilCancelled() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.addClosure("R1", DAY, LocalTime.of(8, 0), LocalTime.of(22, 0));
        service.addClosure("R2", DAY, LocalTime.of(8, 0), LocalTime.of(22, 0));

        SuggestionResult result = service.replacementSuggestions(event.id());
        assertTrue(result.isEmpty());
        assertTrue(result.noResultReport().contains("rejected for room constraints"));
        assertEquals(result.candidatesConsidered(), result.roomRejections());
        // nothing changed: the event keeps its plan and stays flagged
        assertEquals(event, service.event(event.id()));
        assertTrue(service.needsReplan(event.id()));

        service.cancelEvent(event.id(), true);
        assertEquals(EventStatus.CANCELLED, service.event(event.id()).status());
        assertFalse(service.needsReplan(event.id()));
    }

    // ------------------------------------------------------------------ preview

    @Test
    void thePreviewShowsBothPlansWhoCanAttendWhoLosesEligibilityAndWhichResponsesReset() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        service.recordResponse(event.id(), "s2", AttendanceResponse.DECLINED);
        AppState before = service.state();

        ReplacementPreview preview = service.previewReplacement(event.id(), "R2", DAY, TEN);

        assertEquals("R1", preview.oldRoom().id());
        assertEquals(NINE, preview.oldStart());
        assertEquals(TEN, preview.oldEnd());
        assertEquals("R2", preview.newRoom().id());
        assertEquals(DAY, preview.newDate());
        assertEquals(TEN, preview.newStart());
        assertEquals(ELEVEN, preview.newEnd());
        assertTrue(preview.timeChanged());
        assertEquals(List.of("s2", "s3", "s4", "s5"), idsOf(preview.eligible()));
        // s1 could attend at 09:00 but not at 10:00. s6 could attend neither, so they lose nothing.
        assertEquals(List.of("s1"), idsOf(preview.losingEligibility()));
        assertEquals(List.of("s1:ACCEPTED", "s2:DECLINED"), preview.responsesToReset().stream()
                .map(reset -> reset.student().id() + ":" + reset.response()).toList());
        // a preview reserves nothing and is not an undoable step
        assertSame(before, service.state());
    }

    @Test
    void aRoomOnlyPreviewResetsNoResponses() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        ReplacementPreview preview = service.previewReplacement(event.id(), "R2", DAY, NINE);
        assertFalse(preview.timeChanged());
        assertTrue(preview.responsesToReset().isEmpty());
        assertTrue(preview.losingEligibility().isEmpty());
        assertEquals(List.of("s1", "s2", "s3", "s4", "s5"), idsOf(preview.eligible()));
    }

    @Test
    void invalidProposalsAreRejectedAtPreview() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        DraftEvent draft = service.createDraft("Draft", ids(1, 6), DAY, DAY, 60, Set.of(), 3);
        service.addClosure("R2", DAY, TEN, ELEVEN);
        AppState before = service.state();

        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> service.previewReplacement(event.id(), "R1", DAY, NINE)).getMessage().contains("current room and time"));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> service.previewReplacement(event.id(), "R2", DAY, TEN)).getMessage().contains("is closed"));
        assertThrows(IllegalArgumentException.class, () -> service.previewReplacement(event.id(), "R2", DAY.plusDays(1), NINE));
        assertThrows(IllegalArgumentException.class, () -> service.previewReplacement(event.id(), "R2", DAY, LocalTime.of(21, 30)));
        assertThrows(IllegalArgumentException.class, () -> service.previewReplacement(event.id(), "R9", DAY, TEN));
        assertThrows(IllegalArgumentException.class, () -> service.previewReplacement(event.id(), "R2", null, TEN));
        assertThrows(IllegalArgumentException.class, () -> service.previewReplacement(draft.id(), "R2", DAY, NINE));
        assertThrows(IllegalArgumentException.class, () -> service.replacementSuggestions(draft.id()));
        assertThrows(IllegalArgumentException.class, () -> service.confirmReplacement(null));
        assertSame(before, service.state());
    }

    // ------------------------------------------------------------------ confirm

    @Test
    void confirmingATimeChangeMovesTheReservationResetsEveryResponseAndRecordsTheOldPlan() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        service.recordResponse(event.id(), "s2", AttendanceResponse.DECLINED);
        DraftEvent old = service.event(event.id());

        DraftEvent moved = service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, TEN));

        assertEquals(event.id(), moved.id());
        assertEquals(EventStatus.SCHEDULED, moved.status());
        assertEquals("R2", moved.roomId());
        assertEquals(TEN, moved.startTime());
        assertEquals(ELEVEN, moved.endTime());
        assertTrue(moved.responses().values().stream().allMatch(reply -> reply == AttendanceResponse.PENDING));
        assertEquals(moved, service.event(event.id()));

        List<RescheduleRecord> history = service.reschedulingHistory(event.id());
        assertEquals(1, history.size());
        RescheduleRecord entry = history.getFirst();
        assertEquals("R1", entry.oldRoomId());
        assertEquals(NINE, entry.oldStart());
        assertEquals(old.responses(), entry.oldResponses());
        assertEquals("R2", entry.newRoomId());
        assertEquals(TEN, entry.newStart());
        assertTrue(entry.timeChanged());

        // the old slot is free again and s1's old commitment is gone
        DraftEvent next = service.createDraft("Next", ids(1, 6), DAY, DAY, 60, Set.of(), 3);
        service.confirmSuggestion(next.id(), "R1", DAY, NINE);
        service.recordResponse(next.id(), "s1", AttendanceResponse.ACCEPTED);
    }

    @Test
    void confirmingARoomOnlyChangeKeepsEveryResponse() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        service.recordResponse(event.id(), "s2", AttendanceResponse.DECLINED);
        DraftEvent old = service.event(event.id());

        DraftEvent moved = service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, NINE));

        assertEquals("R2", moved.roomId());
        assertEquals(old.responses(), moved.responses());
        assertEquals(AttendanceResponse.ACCEPTED, moved.responses().get("s1"));
        RescheduleRecord entry = service.reschedulingHistory(event.id()).getFirst();
        assertFalse(entry.timeChanged());
        assertEquals(old.responses(), entry.oldResponses());
    }

    @Test
    void movingAFlaggedEventOutOfTheClosedRoomClearsItsFlag() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.addClosure("R1", DAY, NINE, LocalTime.NOON);
        assertTrue(service.needsReplan(event.id()));
        service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, NINE));
        assertFalse(service.needsReplan(event.id()));
        assertTrue(service.eventsNeedingReplan().isEmpty());
    }

    @Test
    void notConfirmingAPreviewChangesNothing() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        AppState before = service.state();
        service.replacementSuggestions(event.id());
        service.previewReplacement(event.id(), "R2", DAY, TEN);
        // the organizer walks away here
        assertSame(before, service.state());
        assertTrue(service.reschedulingHistory(event.id()).isEmpty());
        assertEquals("Schedule Study in Room R1 on " + DAY + " 09:00", service.undo());
    }

    @Test
    void aPreviewWhoseRoomWasTakenIsRejectedAndNothingChanges() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s2", AttendanceResponse.ACCEPTED);
        ReplacementPreview preview = service.previewReplacement(event.id(), "R2", DAY, TEN);
        book(service, "Rival", "R2", TEN); // someone else takes the proposed room first
        AppState before = service.state();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.confirmReplacement(preview));
        assertTrue(error.getMessage().contains("reserved"));
        assertSame(before, service.state());
        assertEquals("R1", service.event(event.id()).roomId());
        assertEquals(AttendanceResponse.ACCEPTED, service.event(event.id()).responses().get("s2"));
        assertTrue(service.reschedulingHistory(event.id()).isEmpty());
    }

    @Test
    void aPreviewGoesStaleWhenAClosureAResponseOrAvailabilityChanges() throws IOException {
        CampusPlanService closed = service();
        DraftEvent first = book(closed, "Study", "R1", NINE);
        ReplacementPreview toClosedRoom = closed.previewReplacement(first.id(), "R2", DAY, TEN);
        closed.addClosure("R2", DAY, TEN, ELEVEN);
        AppState afterClosure = closed.state();
        assertTrue(assertThrows(IllegalArgumentException.class, () -> closed.confirmReplacement(toClosedRoom))
                .getMessage().contains("is closed"));
        assertSame(afterClosure, closed.state());

        CampusPlanService responded = service();
        DraftEvent second = book(responded, "Study", "R1", NINE);
        ReplacementPreview beforeResponse = responded.previewReplacement(second.id(), "R2", DAY, TEN);
        responded.recordResponse(second.id(), "s2", AttendanceResponse.ACCEPTED); // would now be reset, but was not shown
        AppState afterResponse = responded.state();
        assertTrue(assertThrows(IllegalArgumentException.class, () -> responded.confirmReplacement(beforeResponse))
                .getMessage().contains("out of date"));
        assertSame(afterResponse, responded.state());

        CampusPlanService available = service();
        DraftEvent third = book(available, "Study", "R1", NINE);
        ReplacementPreview beforeEdit = available.previewReplacement(third.id(), "R2", DAY, TEN);
        available.setAvailability("s5", DAY, List.of()); // s5 can no longer attend the proposed time
        assertTrue(assertThrows(IllegalArgumentException.class, () -> available.confirmReplacement(beforeEdit))
                .getMessage().contains("out of date"));
        assertEquals("R1", available.event(third.id()).roomId());

        CampusPlanService cancelled = service();
        DraftEvent fourth = book(cancelled, "Study", "R1", NINE);
        ReplacementPreview beforeCancel = cancelled.previewReplacement(fourth.id(), "R2", DAY, TEN);
        cancelled.cancelEvent(fourth.id(), true);
        assertThrows(IllegalArgumentException.class, () -> cancelled.confirmReplacement(beforeCancel));
        assertEquals(EventStatus.CANCELLED, cancelled.event(fourth.id()).status());
    }

    @Test
    void aPreviewCannotBeConfirmedTwice() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        ReplacementPreview preview = service.previewReplacement(event.id(), "R2", DAY, TEN);
        service.confirmReplacement(preview);
        AppState before = service.state();
        assertThrows(IllegalArgumentException.class, () -> service.confirmReplacement(preview));
        assertSame(before, service.state());
        assertEquals(1, service.reschedulingHistory(event.id()).size());
    }

    // ------------------------------------------------------------------ history and undo

    @Test
    void historyKeepsEveryMoveInOrderAndCannotBeEdited() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, NINE));
        service.recordResponse(event.id(), "s3", AttendanceResponse.ACCEPTED);
        service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, TEN));

        List<RescheduleRecord> history = service.reschedulingHistory(event.id());
        assertEquals(2, history.size());
        assertEquals("R1", history.get(0).oldRoomId());
        assertEquals("R2", history.get(1).oldRoomId());
        assertEquals(NINE, history.get(1).oldStart());
        assertEquals(AttendanceResponse.ACCEPTED, history.get(1).oldResponses().get("s3"));
        assertThrows(UnsupportedOperationException.class, history::clear);
        assertThrows(UnsupportedOperationException.class,
                () -> history.get(1).oldResponses().put("s3", AttendanceResponse.DECLINED));
        assertThrows(IllegalArgumentException.class, () -> service.reschedulingHistory("missing"));
    }

    @Test
    void undoRestoresThePlanTheResponsesAndTheHistoryAsOneStepAndRedoReappliesThem() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.recordResponse(event.id(), "s1", AttendanceResponse.ACCEPTED);
        service.recordResponse(event.id(), "s2", AttendanceResponse.DECLINED);
        AppState beforeMove = service.state();
        service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, TEN));
        AppState afterMove = service.state();

        assertEquals("Reschedule Study to Room R2 on " + DAY + " 10:00", service.undo());
        assertSame(beforeMove, service.state());
        DraftEvent restored = service.event(event.id());
        assertEquals("R1", restored.roomId());
        assertEquals(NINE, restored.startTime());
        assertEquals(AttendanceResponse.ACCEPTED, restored.responses().get("s1"));
        assertEquals(AttendanceResponse.DECLINED, restored.responses().get("s2"));
        assertTrue(service.reschedulingHistory(event.id()).isEmpty());

        service.redo();
        assertSame(afterMove, service.state());
        assertEquals("R2", service.event(event.id()).roomId());
        assertEquals(AttendanceResponse.PENDING, service.event(event.id()).responses().get("s1"));
        assertEquals(1, service.reschedulingHistory(event.id()).size());
    }

    @Test
    void aPlanRestoredByUndoStillNeedsReplanningWhileTheClosureExists() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.addClosure("R1", DAY, NINE, TEN);
        service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, NINE));
        assertFalse(service.needsReplan(event.id()));
        service.undo();
        assertEquals("R1", service.event(event.id()).roomId());
        assertTrue(service.needsReplan(event.id()));
    }

    @Test
    void aNewChangeAfterUndoingAMoveClearsRedo() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        service.confirmReplacement(service.previewReplacement(event.id(), "R2", DAY, TEN));
        service.undo();
        service.recordResponse(event.id(), "s2", AttendanceResponse.ACCEPTED);
        assertFalse(service.canRedo());
        assertThrows(IllegalArgumentException.class, service::redo);
        assertEquals("R1", service.event(event.id()).roomId());
    }

    @Test
    void aFailedMoveDoesNotEnterTheUndoHistory() throws IOException {
        CampusPlanService service = service();
        DraftEvent event = book(service, "Study", "R1", NINE);
        ReplacementPreview preview = service.previewReplacement(event.id(), "R2", DAY, TEN);
        service.addClosure("R2", DAY, TEN, ELEVEN);
        assertThrows(IllegalArgumentException.class, () -> service.confirmReplacement(preview));
        // the last undoable step is still the closure, not a half-applied move
        assertTrue(service.undo().startsWith("Close Room R2"));
    }
}
