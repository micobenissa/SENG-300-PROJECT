package campusplan.application;

import campusplan.domain.AppState;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.DraftEvent;
import campusplan.domain.Eligibility;
import campusplan.domain.Room;
import campusplan.domain.Student;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Works out what moving a scheduled event would mean for its participants (CR-02): who can attend the
 * proposed plan, who could attend before but no longer can, and which recorded responses would be reset.
 *
 * It only reads the state. Whether the proposed room is valid is the scheduling rules' job, so the
 * service checks those first and then asks for the preview.
 */
final class ReplacementPlanner {
    private ReplacementPlanner() { }

    static ReplacementPreview preview(AppState state, DraftEvent event, Room newRoom, LocalDate date, LocalTime start) {
        if (!event.isScheduled()) {
            throw new IllegalArgumentException("Only a scheduled event can be replanned; this event is "
                    + event.status() + ".");
        }
        if (newRoom == null || date == null || start == null) {
            throw new IllegalArgumentException("A replacement needs a room, a date and a start time.");
        }
        boolean timeChanged = !date.equals(event.scheduledDate()) || !start.equals(event.startTime());
        if (!timeChanged && newRoom.id().equals(event.roomId())) {
            throw new IllegalArgumentException("That is the event's current room and time.");
        }
        LocalTime end = start.plusMinutes(event.durationMinutes());
        Map<String, Student> students = state.students().stream()
                .collect(Collectors.toMap(Student::id, Function.identity()));
        Room oldRoom = state.rooms().stream().filter(room -> room.id().equals(event.roomId())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown room ID: " + event.roomId()));

        List<Student> eligible = new ArrayList<>();
        List<Student> losing = new ArrayList<>();
        List<ReplacementPreview.ResetResponse> resets = new ArrayList<>();
        for (String id : event.inviteeIds()) {
            // the event's own accepted replies are ignored for both plans, like in the suggestions
            boolean canAttendNew = Eligibility.ineligibleReason(state, id, date, start, end, event.id()).isEmpty();
            boolean canAttendOld = Eligibility.ineligibleReason(state, id, event.scheduledDate(),
                    event.startTime(), event.endTime(), event.id()).isEmpty();
            if (canAttendNew) {
                eligible.add(students.get(id));
            } else if (canAttendOld) {
                losing.add(students.get(id));
            }
            // a room-only change keeps every response, so there is nothing to reset
            AttendanceResponse response = event.responses().get(id);
            if (timeChanged && response != AttendanceResponse.PENDING) {
                resets.add(new ReplacementPreview.ResetResponse(students.get(id), response));
            }
        }
        return new ReplacementPreview(event.id(), event.title(), oldRoom, event.scheduledDate(),
                event.startTime(), event.endTime(), newRoom, date, start, end, eligible, losing, resets);
    }
}
