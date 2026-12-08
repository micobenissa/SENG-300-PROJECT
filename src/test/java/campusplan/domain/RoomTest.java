package campusplan.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/* tests the room rules: capacity and name ranges with their boundaries, required fields, immutable features, and how reservations of one room may or may not
 * overlap at the domain level (AppState).
 */
class RoomTest {
    private static final LocalDate DAY = LocalDate.of(2026, 11, 16);

    // CAPACITY RANGE

    // 1 and 100 are the smallest and largest capacities allowed
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 99, 100})
    void capacitiesFromOneToOneHundredAreAccepted(int capacity) {
        assertEquals(capacity, new Room("r1", "Room", capacity, Set.of()).capacity());
    }

    // capacities that are out of bounds are rejected
    @ParameterizedTest
    @ValueSource(ints = {0, -1, 101, 1000})
    void capacitiesOutsideOneToOneHundredAreRejected(int capacity) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new Room("r1", "Room", capacity, Set.of()));
        assertEquals("Room capacity must be 1-100.", error.getMessage());
    }

    // NAME AND ID

    // name has character limit 1-60
    @Test
    void namesFromOneToSixtyCharactersAreAccepted() {
        assertEquals("x", new Room("r1", "x", 1, Set.of()).name());
        assertEquals("x".repeat(60), new Room("r1", "x".repeat(60), 1, Set.of()).name());
    }

    // if name length is outside of limit, reject.
    @Test
    void aSixtyOneCharacterNameIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Room("r1", "x".repeat(61), 1, Set.of()));
    }

    // trimming happens before the length check, so padding does not count.
    @Test
    void namesAndIdsAreTrimmedBeforeTheLengthCheck() {
        Room room = new Room(" r1 ", "  " + "x".repeat(60) + "  ", 1, Set.of());
        assertEquals("r1", room.id());
        assertEquals("x".repeat(60), room.name());
    }

    // null, empty, and all space names are not valid names and are rejected
    @Test
    void blankOrMissingNameAndIdAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Room("r1", null, 1, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new Room("r1", "   ", 1, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new Room(null, "Room", 1, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new Room("", "Room", 1, Set.of()));
    }

    // FEATURES

    // room keeps its own private copy of the features, so changing the original set doesn't affect the room.
    @Test
    void featuresAreCopiedAndCannotBeChanged() {
        Set<Feature> features = new HashSet<>(Set.of(Feature.WHITEBOARD));
        Room room = new Room("r1", " Study Room ", 1, features);

        // emptying caller's set doesn't affect the room features
        features.clear();
        assertEquals("Study Room", room.name());
        assertEquals(Set.of(Feature.WHITEBOARD), room.features());
        assertThrows(UnsupportedOperationException.class, () -> room.features().clear());
    }

    // both extremes of rooms (no feature, all features) are valid rooms.
    @Test
    void noFeaturesAndEveryFeatureAreBothAccepted() {
        assertEquals(Set.of(), new Room("r1", "Room", 1, Set.of()).features());
        assertEquals(EnumSet.allOf(Feature.class), new Room("r1", "Room", 1, EnumSet.allOf(Feature.class)).features());
    }

    // feature set can't be missing or contain a null entry
    @Test
    void missingFeatureSetOrNullFeatureIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Room("r1", "Room", 1, null));

        // sneaking a null entry in via a hashset (because Set.of() doesn't allow nulls)
        Set<Feature> invalid = new HashSet<>();
        invalid.add(null);
        assertThrows(IllegalArgumentException.class, () -> new Room("r1", "Room", 1, invalid));
    }

    // RESERVATION OVERLAP IN ONE ROOM

    // 60 min booking for Cedar from 13:00 to 14:00. another booking in Cedar that overlaps it in any way is rejected
    @ParameterizedTest
    @CsvSource({"13:00", "13:30", "12:30"})
    void overlappingBookingsInTheSameRoomAreRejected(String secondStart) {
        DraftEvent first = event("e1").scheduledAt("R1", DAY, LocalTime.of(13, 0));
        DraftEvent second = event("e2").scheduledAt("R1", DAY, LocalTime.parse(secondStart));

        // overlap caught when app state built, which will throw exception
        assertThrows(IllegalArgumentException.class, () -> state(first, second));
    }

    // adjacent bookings are fine without overlaps
    @Test
    void backToBackBookingsInTheSameRoomAreAllowed() {
        AppState state = state(
                event("e1").scheduledAt("R1", DAY, LocalTime.of(13, 0)),
                event("e2").scheduledAt("R1", DAY, LocalTime.of(12, 0)),
                event("e3").scheduledAt("R1", DAY, LocalTime.of(14, 0)));
        assertEquals(3, state.events().size());
    }

    // same time slot is fine if room and/or date is different
    @Test
    void theSameTimeInAnotherRoomOrOnAnotherDayIsAllowed() {
        AppState state = state(
                event("e1").scheduledAt("R1", DAY, LocalTime.of(13, 0)),
                event("e2").scheduledAt("R2", DAY, LocalTime.of(13, 0)),
                event("e3").scheduledAt("R1", DAY.plusDays(1), LocalTime.of(13, 0)));
        assertEquals(3, state.events().size());
    }

    // cancelled booking frees the room
    @Test
    void aCancelledBookingFreesTheRoom() {
        // bookings are the same except one is cancelled
        AppState state = state(
                event("e1").scheduledAt("R1", DAY, LocalTime.of(13, 0)).cancelled(),
                event("e2").scheduledAt("R1", DAY, LocalTime.of(13, 0)));
        assertEquals(2, state.events().size());
    }

    // HELPERS

    // 60 min event for two students that can be scheduled on DAY or day after
    private static DraftEvent event(String id) {
        return new DraftEvent(id, "Event " + id, List.of("s1", "s2"), DAY, DAY.plusDays(1), 60, Set.of(), 2);
    }

    // builds app state with two students and two rooms (R1 = Cedar, R2 = Maple, both with four seats), no availability and whatever events the test checks
    private static AppState state(DraftEvent... events) {
        return new AppState(List.of(new Student("s1", "A", "a@x.ca"), new Student("s2", "B", "b@x.ca")), List.of(new Room("R1", "Cedar", 4, Set.of()), new Room("R2", "Maple", 4, Set.of())), List.of(), List.of(events));
    }
}