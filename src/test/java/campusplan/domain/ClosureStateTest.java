package campusplan.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Closures, the NEEDS_REPLAN flag and rescheduling history inside the application state (CR-01, CR-02). */
class ClosureStateTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 7);
    private static final LocalTime NINE = LocalTime.of(9, 0);

    private static final List<Student> STUDENTS = List.of(new Student("s1", "Ava", "ava@x.ca"),
            new Student("s2", "Ben", "ben@x.ca"));
    private static final List<Room> ROOMS = List.of(new Room("R1", "Cedar", 4, Set.of()),
            new Room("R2", "Maple", 4, Set.of()));
    private static final List<Availability> FREE = List.of(
            new Availability("s1", DAY, NINE, LocalTime.NOON), new Availability("s2", DAY, NINE, LocalTime.NOON));

    private static DraftEvent scheduled(String id, String room, LocalTime start) {
        return new DraftEvent(id, "Event " + id, List.of("s1", "s2"), DAY, DAY, 60, Set.of(), 2)
                .scheduledAt(room, DAY, start);
    }

    private static RoomClosure closure(String id, String room, String start, String end) {
        return new RoomClosure(id, room, DAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static AppState state(List<DraftEvent> events, List<RoomClosure> closures, List<RescheduleRecord> history) {
        return new AppState(STUDENTS, ROOMS, FREE, events, closures, history);
    }

    @Test
    void theFourListConstructorStartsWithNoClosuresOrHistory() {
        AppState state = new AppState(STUDENTS, ROOMS, FREE, List.of());
        assertTrue(state.closures().isEmpty());
        assertTrue(state.reschedulingHistory().isEmpty());
        assertFalse(state.isEmpty());
        assertTrue(AppState.empty().isEmpty());
    }

    @Test
    void aClosureOverAnExistingReservationIsAllowedAndFlagsTheEvent() {
        DraftEvent event = scheduled("e1", "R1", NINE).withResponse("s1", AttendanceResponse.ACCEPTED);
        AppState state = state(List.of(event), List.of(closure("c1", "R1", "09:30", "10:30")), List.of());
        // the reservation and the accepted response are still there
        assertEquals(event, state.events().getFirst());
        assertEquals(EventStatus.SCHEDULED, state.events().getFirst().status());
        assertTrue(state.needsReplan(event));
        assertEquals(List.of("c1"), state.closuresAffecting(event).stream().map(RoomClosure::id).toList());
    }

    @Test
    void theFlagNeedsTheSameRoomAnOverlapAndAScheduledEvent() {
        DraftEvent event = scheduled("e1", "R1", NINE);
        assertFalse(state(List.of(event), List.of(closure("c1", "R2", "09:00", "10:00")), List.of()).needsReplan(event));
        // a closure that starts exactly when the event ends does not touch it
        assertFalse(state(List.of(event), List.of(closure("c1", "R1", "10:00", "11:00")), List.of()).needsReplan(event));
        assertFalse(state(List.of(event), List.of(closure("c1", "R1", "08:00", "09:00")), List.of()).needsReplan(event));
        DraftEvent draft = new DraftEvent("e2", "Draft", List.of("s1", "s2"), DAY, DAY, 60, Set.of(), 2);
        AppState closed = state(List.of(draft, event.cancelled()), List.of(closure("c1", "R1", "08:00", "22:00")), List.of());
        assertFalse(closed.needsReplan(draft));
        assertFalse(closed.needsReplan(closed.events().get(1)));
    }

    @Test
    void overlappingClosuresMayCoexistAndActAsTheirUnion() {
        AppState state = state(List.of(), List.of(closure("c1", "R1", "09:00", "11:00"),
                closure("c2", "R1", "10:00", "12:00")), List.of());
        assertEquals(2, state.closures().size());
        assertTrue(state.roomClosed("R1", DAY, LocalTime.of(9, 0), LocalTime.of(9, 30)));
        assertTrue(state.roomClosed("R1", DAY, LocalTime.of(11, 30), LocalTime.NOON));
        assertTrue(state.roomClosed("R1", DAY, LocalTime.of(10, 30), LocalTime.of(11, 30)));
        assertFalse(state.roomClosed("R1", DAY, LocalTime.NOON, LocalTime.of(13, 0)));
        assertFalse(state.roomClosed("R2", DAY, LocalTime.of(9, 0), LocalTime.of(10, 0)));
    }

    @Test
    void duplicateClosuresUnknownRoomsAndRepeatedIdsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> state(List.of(),
                List.of(closure("c1", "R1", "09:00", "10:00"), closure("c2", "R1", "09:00", "10:00")), List.of()));
        assertThrows(IllegalArgumentException.class, () -> state(List.of(),
                List.of(closure("c1", "R9", "09:00", "10:00")), List.of()));
        assertThrows(IllegalArgumentException.class, () -> state(List.of(),
                List.of(closure("c1", "R1", "09:00", "10:00"), closure("c1", "R2", "09:00", "10:00")), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new AppState(STUDENTS, ROOMS, FREE, List.of(), null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new AppState(STUDENTS, ROOMS, FREE, List.of(), List.of(), null));
    }

    @Test
    void movingToANewTimeResetsResponsesAndARoomOnlyMoveKeepsThem() {
        DraftEvent event = scheduled("e1", "R1", NINE).withResponse("s1", AttendanceResponse.ACCEPTED)
                .withResponse("s2", AttendanceResponse.DECLINED);
        DraftEvent roomOnly = event.movedTo("R2", DAY, NINE);
        assertEquals("R2", roomOnly.roomId());
        assertEquals(event.responses(), roomOnly.responses());
        DraftEvent later = event.movedTo("R1", DAY, LocalTime.of(10, 0));
        assertEquals(LocalTime.of(11, 0), later.endTime());
        assertTrue(later.responses().values().stream().allMatch(reply -> reply == AttendanceResponse.PENDING));
        assertEquals(event.id(), later.id());
        assertEquals(EventStatus.SCHEDULED, later.status());
        DraftEvent draft = new DraftEvent("e2", "Draft", List.of("s1", "s2"), DAY, DAY, 60, Set.of(), 2);
        assertThrows(IllegalArgumentException.class, () -> draft.movedTo("R1", DAY, NINE));
        assertThrows(IllegalArgumentException.class, () -> event.cancelled().movedTo("R1", DAY, NINE));
    }

    @Test
    void historyEntriesKeepTheOldPlanAndMustReferToKnownEventsAndRooms() {
        DraftEvent event = scheduled("e1", "R2", NINE);
        RescheduleRecord entry = new RescheduleRecord("e1", "R1", DAY, NINE, LocalTime.of(10, 0),
                Map.of("s1", AttendanceResponse.ACCEPTED, "s2", AttendanceResponse.PENDING),
                "R2", DAY, NINE, LocalTime.of(10, 0));
        assertFalse(entry.timeChanged());
        AppState state = state(List.of(event), List.of(), List.of(entry));
        assertEquals(List.of(entry), state.historyOf("e1"));
        assertTrue(state.historyOf("other").isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> state.reschedulingHistory().add(entry));
        assertThrows(UnsupportedOperationException.class,
                () -> entry.oldResponses().put("s1", AttendanceResponse.DECLINED));

        RescheduleRecord unknownEvent = new RescheduleRecord("e9", "R1", DAY, NINE, LocalTime.of(10, 0),
                Map.of(), "R2", DAY, NINE, LocalTime.of(10, 0));
        assertThrows(IllegalArgumentException.class, () -> state(List.of(event), List.of(), List.of(unknownEvent)));
        RescheduleRecord unknownRoom = new RescheduleRecord("e1", "R9", DAY, NINE, LocalTime.of(10, 0),
                Map.of(), "R2", DAY, NINE, LocalTime.of(10, 0));
        assertThrows(IllegalArgumentException.class, () -> state(List.of(event), List.of(), List.of(unknownRoom)));
        // an entry that changes nothing is not a move
        assertThrows(IllegalArgumentException.class, () -> new RescheduleRecord("e1", "R1", DAY, NINE,
                LocalTime.of(10, 0), Map.of(), "R1", DAY, NINE, LocalTime.of(10, 0)));
        assertTrue(new RescheduleRecord("e1", "R1", DAY, NINE, LocalTime.of(10, 0), Map.of(), "R1", DAY,
                LocalTime.of(10, 0), LocalTime.of(11, 0)).timeChanged());
    }
}