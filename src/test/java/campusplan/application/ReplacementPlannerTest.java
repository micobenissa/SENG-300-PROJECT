package campusplan.application;

import campusplan.domain.AppState;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.Availability;
import campusplan.domain.DraftEvent;
import campusplan.domain.Room;
import campusplan.domain.Student;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static campusplan.application.scheduling.PlanFixture.*;
import static org.junit.jupiter.api.Assertions.*;

/** What a move means for the participants: eligibility, lost eligibility and response resets (CR-02). */
class ReplacementPlannerTest {
    private static final LocalTime NINE = LocalTime.of(9, 0);
    private static final LocalTime TEN = LocalTime.of(10, 0);
    private static final Room R1 = room("R1", 6);
    private static final Room R2 = room("R2", 8);

    /** Student 1 is free 09:00-10:00 only, students 2-4 are free 09:00-12:00 and student 5 is never free. */
    private static AppState state(DraftEvent... events) {
        List<Availability> availability = new ArrayList<>(freeAll(ids(2, 4), DAY, "09:00", "12:00"));
        availability.add(free("s1", DAY, "09:00", "10:00"));
        return new AppState(students(5), List.of(R1, R2), availability, List.of(events));
    }

    private static DraftEvent scheduled(String id, String room, LocalTime start) {
        return draft(id, ids(1, 5), 60, 2).scheduledAt(room, DAY, start);
    }

    private static List<String> idsOf(List<Student> students) {
        return students.stream().map(Student::id).toList();
    }

    @Test
    void aTimeChangeListsWhoCanAttendWhoLosesEligibilityAndEveryRecordedResponse() {
        DraftEvent event = scheduled("e1", "R1", NINE).withResponse("s1", AttendanceResponse.ACCEPTED)
                .withResponse("s3", AttendanceResponse.DECLINED);
        ReplacementPreview preview = ReplacementPlanner.preview(state(event), event, R2, DAY, TEN);

        assertEquals("e1", preview.eventId());
        assertEquals(R1, preview.oldRoom());
        assertEquals(NINE, preview.oldStart());
        assertEquals(TEN, preview.oldEnd());
        assertEquals(R2, preview.newRoom());
        assertEquals(TEN, preview.newStart());
        assertEquals(LocalTime.of(11, 0), preview.newEnd());
        assertTrue(preview.timeChanged());
        assertEquals(List.of("s2", "s3", "s4"), idsOf(preview.eligible()));
        // s1 is free at 09:00 but not at 10:00. s5 was never eligible, so they do not lose anything.
        assertEquals(List.of("s1"), idsOf(preview.losingEligibility()));
        // PENDING responses are not listed because resetting them changes nothing
        assertEquals(List.of("s1:ACCEPTED", "s3:DECLINED"), preview.responsesToReset().stream()
                .map(reset -> reset.student().id() + ":" + reset.response()).toList());
    }

    @Test
    void aRoomOnlyChangeResetsNothingAndNobodyLosesEligibility() {
        DraftEvent event = scheduled("e1", "R1", NINE).withResponse("s1", AttendanceResponse.ACCEPTED)
                .withResponse("s2", AttendanceResponse.DECLINED);
        ReplacementPreview preview = ReplacementPlanner.preview(state(event), event, R2, DAY, NINE);
        assertFalse(preview.timeChanged());
        assertTrue(preview.responsesToReset().isEmpty());
        assertTrue(preview.losingEligibility().isEmpty());
        assertEquals(List.of("s1", "s2", "s3", "s4"), idsOf(preview.eligible()));
    }

    @Test
    void anAcceptanceOfThisEventDoesNotCountAgainstTheStudentButOneElsewhereDoes() {
        DraftEvent event = scheduled("e1", "R1", NINE).withResponse("s2", AttendanceResponse.ACCEPTED);
        DraftEvent other = scheduled("e2", "R2", TEN).withResponse("s3", AttendanceResponse.ACCEPTED);
        // moving e1 to 09:30 overlaps its own old time (ignored) and the other event (counted for s3)
        ReplacementPreview preview = ReplacementPlanner.preview(state(event, other), event, R1, DAY, LocalTime.of(9, 30));
        assertEquals(List.of("s2", "s4"), idsOf(preview.eligible()));
        assertEquals(List.of("s1", "s3"), idsOf(preview.losingEligibility()));
    }

    @Test
    void allPendingResponsesMeanNothingToResetEvenWhenTheTimeChanges() {
        DraftEvent event = scheduled("e1", "R1", NINE);
        ReplacementPreview preview = ReplacementPlanner.preview(state(event), event, R1, DAY, TEN);
        assertTrue(preview.timeChanged());
        assertTrue(preview.responsesToReset().isEmpty());
    }

    @Test
    void aPreviewIsOnlyForAScheduledEventAndARealChange() {
        DraftEvent event = scheduled("e1", "R1", NINE);
        DraftEvent draft = draft("e2", ids(1, 5), 60, 2);
        AppState state = state(event, draft);
        assertThrows(IllegalArgumentException.class, () -> ReplacementPlanner.preview(state, event, R1, DAY, NINE));
        assertThrows(IllegalArgumentException.class, () -> ReplacementPlanner.preview(state, draft, R1, DAY, NINE));
        assertThrows(IllegalArgumentException.class,
                () -> ReplacementPlanner.preview(state, event.cancelled(), R1, DAY, NINE));
        assertThrows(IllegalArgumentException.class, () -> ReplacementPlanner.preview(state, event, null, DAY, TEN));
        assertThrows(IllegalArgumentException.class, () -> ReplacementPlanner.preview(state, event, R2, null, TEN));
        assertThrows(IllegalArgumentException.class, () -> ReplacementPlanner.preview(state, event, R2, DAY, null));
    }

    @Test
    void twoPreviewsOfTheSameStateAreEqualAndTheListsCannotBeChanged() {
        DraftEvent event = scheduled("e1", "R1", NINE).withResponse("s1", AttendanceResponse.ACCEPTED);
        AppState state = state(event);
        ReplacementPreview first = ReplacementPlanner.preview(state, event, R2, DAY, TEN);
        assertEquals(first, ReplacementPlanner.preview(state, event, R2, DAY, TEN));
        assertNotEquals(first, ReplacementPlanner.preview(state, event, R1, DAY, TEN));
        assertThrows(UnsupportedOperationException.class, () -> first.eligible().clear());
        assertThrows(UnsupportedOperationException.class, () -> first.responsesToReset().clear());
    }
}
