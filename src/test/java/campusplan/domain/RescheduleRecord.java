package campusplan.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

/**
 * One entry in the read-only rescheduling history (CR-02).
 *
 * It keeps the plan an event had before it was moved, with the responses recorded at that moment,
 * and the plan that replaced it. Entries are only ever added, in the order the moves happened.
 */
public record RescheduleRecord(String eventId,
                               String oldRoomId, LocalDate oldDate, LocalTime oldStart, LocalTime oldEnd,
                               Map<String, AttendanceResponse> oldResponses,
                               String newRoomId, LocalDate newDate, LocalTime newStart, LocalTime newEnd) {
    public RescheduleRecord {
        eventId = Rules.text(eventId, "Event ID", Integer.MAX_VALUE);
        oldRoomId = Rules.text(oldRoomId, "Old room ID", Integer.MAX_VALUE);
        newRoomId = Rules.text(newRoomId, "New room ID", Integer.MAX_VALUE);
        Rules.present(oldDate, "Old date");
        Rules.present(oldStart, "Old start time");
        Rules.present(oldEnd, "Old end time");
        Rules.present(newDate, "New date");
        Rules.present(newStart, "New start time");
        Rules.present(newEnd, "New end time");
        Rules.present(oldResponses, "Old responses");
        Rules.items(oldResponses.values(), "Old responses");
        oldResponses = Map.copyOf(oldResponses);
        if (!oldStart.isBefore(oldEnd) || !newStart.isBefore(newEnd)) {
            throw new IllegalArgumentException("A history entry needs start times before end times.");
        }
        if (oldRoomId.equals(newRoomId) && oldDate.equals(newDate) && oldStart.equals(newStart)) {
            throw new IllegalArgumentException("A history entry must record a changed room or time.");
        }
    }

    /** True when the date or time changed, which is when responses were reset to PENDING. */
    public boolean timeChanged() {
        return !oldDate.equals(newDate) || !oldStart.equals(newStart);
    }
}