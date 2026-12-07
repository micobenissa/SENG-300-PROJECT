package campusplan.domain;

import java.time.LocalDate;
import java.time.LocalTime;

// defining a time on a given date where a room cannot be used (CR-01). follows same rules as availability, but intervals are not inclusive
    // if a room closure is done at 11:00, it doesn't affect an event that starts at 11:00
public record RoomClosure(String id, String roomId, LocalDate date, LocalTime start, LocalTime end) {
    public RoomClosure {
        // validating ids (no length limit)
        id = Rules.text(id, "Closure ID", Integer.MAX_VALUE);
        roomId = Rules.text(roomId, "Room ID", Integer.MAX_VALUE);

        // making sure date and start + end times were actually provided
        Rules.present(date, "Closure date");
        Rules.present(start, "Start time");
        Rules.present(end, "End time");

        // checking time to see if its valid
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("Start time must be before end time."); // interval is valid
        }
        if (start.isBefore(LocalTime.of(8, 0)) || end.isAfter(LocalTime.of(22, 0))) {
            throw new IllegalArgumentException("A closure must be within 08:00-22:00."); // within operating hours
        }
        if (!boundary(start) || !boundary(end)) {
            throw new IllegalArgumentException("Times must use 30-minute boundaries."); // starting and ending on 30 minute intervals
        }
    }

    // whether a time starts and ends on 30 minute intervals
    private static boolean boundary(LocalTime time) {
        return time.getMinute() % 30 == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }

    // returns true if a room closure gets in the way of a proposed room and time
    public boolean overlaps(String room, LocalDate day, LocalTime from, LocalTime to) {
        return roomId.equals(room) && date.equals(day) && start.isBefore(to) && from.isBefore(end);
    }

    // checking to see whether another closure covers the same room with the exact same date, start, and end times.
    // for duplicates.
    public boolean samePeriod(RoomClosure other) {
        return roomId.equals(other.roomId) && date.equals(other.date) && start.equals(other.start) && end.equals(other.end);
    }
}