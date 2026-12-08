package campusplan.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public record AppState(List<Student> students, List<Room> rooms,
                       List<Availability> availability, List<DraftEvent> events,
                       List<RoomClosure> closures, List<RescheduleRecord> reschedulingHistory) {

    /** A state with no closures and no rescheduling history, as every P1 and P2 state was. */
    public AppState(List<Student> students, List<Room> rooms,
                    List<Availability> availability, List<DraftEvent> events) {
        this(students, rooms, availability, events, List.of(), List.of());
    }

    public AppState {
        Rules.items(students, "Students");
        Rules.items(rooms, "Rooms");
        Rules.items(availability, "Availability");
        Rules.items(events, "Events");
        Rules.items(closures, "Room closures");
        Rules.items(reschedulingHistory, "Rescheduling history");
        // Keep callers from changing the lists after this state has been checked.
        students = List.copyOf(students);
        rooms = List.copyOf(rooms);
        events = List.copyOf(events);
        closures = List.copyOf(closures);
        reschedulingHistory = List.copyOf(reschedulingHistory);

        Set<String> studentIds = new HashSet<>();
        Set<String> emails = new HashSet<>();
        for (Student student : students) {
            if (!studentIds.add(student.id()) || !emails.add(student.email())) {
                throw new IllegalArgumentException("Student IDs and emails must be unique.");
            }
        }
        Set<String> roomIds = new HashSet<>();
        Set<String> roomNames = new HashSet<>();
        for (Room room : rooms) {
            if (!roomIds.add(room.id()) || !roomNames.add(room.name().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Room IDs and names must be unique.");
            }
        }
        Set<String> eventIds = new HashSet<>();
        for (DraftEvent event : events) {
            if (!eventIds.add(event.id())) {
                throw new IllegalArgumentException("Event IDs must be unique.");
            }
            if (!studentIds.containsAll(event.inviteeIds())) {
                throw new IllegalArgumentException("Event contains an unknown student ID.");
            }
        }
        for (Availability interval : availability) {
            if (!studentIds.contains(interval.studentId())) {
                throw new IllegalArgumentException("Availability contains an unknown student ID.");
            }
        }
        availability = mergeIntervals(availability);
        checkSchedule(rooms, availability, events);
        checkClosuresAndHistory(roomIds, eventIds, closures, reschedulingHistory);
    }

    // Closures may overlap each other and may overlap existing reservations (those events are flagged,
    // not removed). Only exact duplicates and unknown references are rejected.
    private static void checkClosuresAndHistory(Set<String> roomIds, Set<String> eventIds,
                                                List<RoomClosure> closures, List<RescheduleRecord> history) {
        Set<String> closureIds = new HashSet<>();
        for (int i = 0; i < closures.size(); i++) {
            RoomClosure closure = closures.get(i);
            if (!closureIds.add(closure.id())) {
                throw new IllegalArgumentException("Closure IDs must be unique.");
            }
            if (!roomIds.contains(closure.roomId())) {
                throw new IllegalArgumentException("A closure uses an unknown room.");
            }
            for (int j = i + 1; j < closures.size(); j++) {
                if (closure.samePeriod(closures.get(j))) {
                    throw new IllegalArgumentException("The same closure is recorded twice for a room.");
                }
            }
        }
        for (RescheduleRecord entry : history) {
            if (!eventIds.contains(entry.eventId())) {
                throw new IllegalArgumentException("Rescheduling history refers to an unknown event.");
            }
            if (!roomIds.contains(entry.oldRoomId()) || !roomIds.contains(entry.newRoomId())) {
                throw new IllegalArgumentException("Rescheduling history refers to an unknown room.");
            }
        }
    }

    // Reservations and accepted attendance must never conflict, in any state the app can hold or load.
    private static void checkSchedule(List<Room> rooms, List<Availability> availability, List<DraftEvent> events) {
        Set<String> roomIds = new HashSet<>();
        rooms.forEach(room -> roomIds.add(room.id()));
        List<DraftEvent> scheduled = events.stream().filter(DraftEvent::isScheduled).toList();
        for (int i = 0; i < scheduled.size(); i++) {
            DraftEvent event = scheduled.get(i);
            if (!roomIds.contains(event.roomId())) {
                throw new IllegalArgumentException("Event \"" + event.title() + "\" uses an unknown room.");
            }
            for (int j = i + 1; j < scheduled.size(); j++) {
                DraftEvent other = scheduled.get(j);
                if (event.roomId().equals(other.roomId())
                        && event.overlaps(other.scheduledDate(), other.startTime(), other.endTime())) {
                    throw new IllegalArgumentException("Events \"" + event.title() + "\" and \"" + other.title()
                            + "\" reserve the same room at overlapping times.");
                }
                for (String studentId : event.inviteeIds()) {
                    if (event.responses().get(studentId) == AttendanceResponse.ACCEPTED
                            && other.responses().get(studentId) == AttendanceResponse.ACCEPTED
                            && event.overlaps(other.scheduledDate(), other.startTime(), other.endTime())) {
                        throw new IllegalArgumentException("A student accepted overlapping events \""
                                + event.title() + "\" and \"" + other.title() + "\".");
                    }
                }
            }
            for (String studentId : event.inviteeIds()) {
                if (event.responses().get(studentId) == AttendanceResponse.ACCEPTED
                        && availability.stream().noneMatch(interval -> interval.studentId().equals(studentId)
                        && interval.covers(event.scheduledDate(), event.startTime(), event.endTime()))) {
                    throw new IllegalArgumentException("A student accepted \"" + event.title()
                            + "\" without availability for the whole time.");
                }
            }
        }
    }

    public AppState withStudents(List<Student> students) {
        return new AppState(students, rooms, availability, events, closures, reschedulingHistory);
    }

    public AppState withAvailability(List<Availability> availability) {
        return new AppState(students, rooms, availability, events, closures, reschedulingHistory);
    }

    public AppState withEvents(List<DraftEvent> events) {
        return new AppState(students, rooms, availability, events, closures, reschedulingHistory);
    }

    public AppState withClosures(List<RoomClosure> closures) {
        return new AppState(students, rooms, availability, events, closures, reschedulingHistory);
    }

    /** A moved event and its history entry change together, so one state holds both. */
    public AppState withEventsAndHistory(List<DraftEvent> events, List<RescheduleRecord> reschedulingHistory) {
        return new AppState(students, rooms, availability, events, closures, reschedulingHistory);
    }

    /** True when any closure covers part of this room and half-open interval. Overlapping closures act as one. */
    public boolean roomClosed(String roomId, LocalDate date, LocalTime start, LocalTime end) {
        return closures.stream().anyMatch(closure -> closure.overlaps(roomId, date, start, end));
    }

    /** The closures that overlap a scheduled event's room and time. Empty for drafts and cancelled events. */
    public List<RoomClosure> closuresAffecting(DraftEvent event) {
        if (!event.isScheduled()) {
            return List.of();
        }
        return closures.stream().filter(closure -> closure.overlaps(event.roomId(), event.scheduledDate(),
                event.startTime(), event.endTime())).toList();
    }

    /**
     * The NEEDS_REPLAN flag. It is worked out from the current closures and never stored, so removing
     * the last overlapping closure, cancelling the event or moving it clears the flag by itself.
     */
    public boolean needsReplan(DraftEvent event) {
        return !closuresAffecting(event).isEmpty();
    }

    /** The earlier plans of one event, oldest first. */
    public List<RescheduleRecord> historyOf(String eventId) {
        return reschedulingHistory.stream().filter(entry -> entry.eventId().equals(eventId)).toList();
    }

    /** Sorts intervals and joins overlapping or touching ones for each student and date. */
    public static List<Availability> mergeIntervals(List<Availability> intervals) {
        // Put each student's intervals in order before joining touching ones.
        List<Availability> sorted = intervals.stream().sorted(Comparator
                .comparing(Availability::studentId).thenComparing(Availability::date)
                .thenComparing(Availability::start).thenComparing(Availability::end)).toList();
        List<Availability> result = new ArrayList<>();
        for (Availability next : sorted) {
            if (!result.isEmpty()) {
                Availability last = result.getLast();
                if (last.studentId().equals(next.studentId()) && last.date().equals(next.date())
                        && !next.start().isAfter(last.end())) {
                    // Joined intervals also cover events crossing their shared boundary.
                    result.set(result.size() - 1, new Availability(last.studentId(), last.date(),
                            last.start(), last.end().isAfter(next.end()) ? last.end() : next.end()));
                    continue;
                }
            }
            result.add(next);
        }
        return List.copyOf(result);
    }

    public static AppState empty() {
        return new AppState(List.of(), List.of(), List.of(), List.of());
    }

    public boolean isEmpty() {
        return students.isEmpty() && rooms.isEmpty() && availability.isEmpty() && events.isEmpty()
                && closures.isEmpty() && reschedulingHistory.isEmpty();
    }
}