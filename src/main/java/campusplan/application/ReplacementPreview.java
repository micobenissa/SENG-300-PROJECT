package campusplan.application;

import campusplan.domain.AttendanceResponse;
import campusplan.domain.Room;
import campusplan.domain.Student;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * What moving a scheduled event to another room or time would do, shown before the organizer confirms (CR-02).
 *
 * A preview changes nothing. Confirming it works the preview out again from the current state and
 * only goes ahead when the two match, so a preview that has gone out of date is rejected.
 *
 * @param eligible invitees who can attend the proposed plan
 * @param losingEligibility invitees who can attend the current plan but not the proposed one
 * @param responsesToReset responses that would go back to PENDING; empty for a room-only change
 */
public record ReplacementPreview(String eventId, String title,
                                 Room oldRoom, LocalDate oldDate, LocalTime oldStart, LocalTime oldEnd,
                                 Room newRoom, LocalDate newDate, LocalTime newStart, LocalTime newEnd,
                                 List<Student> eligible, List<Student> losingEligibility,
                                 List<ResetResponse> responsesToReset) {
    public ReplacementPreview {
        eligible = List.copyOf(eligible);
        losingEligibility = List.copyOf(losingEligibility);
        responsesToReset = List.copyOf(responsesToReset);
    }

    /** True when the date or start time changes. Only then are responses reset. */
    public boolean timeChanged() {
        return !oldDate.equals(newDate) || !oldStart.equals(newStart);
    }

    /** One invitee whose recorded response would be replaced by PENDING. */
    public record ResetResponse(Student student, AttendanceResponse response) { }
}
