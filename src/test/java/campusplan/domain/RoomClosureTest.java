package campusplan.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// closure uses the same interval rules as availability (CR-01)
class RoomClosureTest {
    // defining the date for all tests so only the times and rooms change between cases
    private static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    // creating a closure instance in R1
    private static RoomClosure closure(String start, String end) {
        return new RoomClosure("c1", "R1", DAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    // making sure valid closures work (edge cases, first slot of opening horus (08:00) to the very last slot at 22:00)
    @ParameterizedTest
    @CsvSource({"08:00,08:30", "08:00,22:00", "21:30,22:00", "12:00,14:00"})
    void acceptsIntervalsOnTheOpeningHourEdges(String start, String end) {
        RoomClosure closure = closure(start, end);
        assertEquals(LocalTime.parse(start), closure.start());
        assertEquals(LocalTime.parse(end), closure.end());
    }

    // all of these times break one rule so all should be rejected (empty/backwards range, starting too early/late, not on a 30 minute interval)
    // one booking is off by a nanosecond or so to ensure the check is strict
    @ParameterizedTest
    @CsvSource({"12:00,12:00", "14:00,12:00", "07:30,09:00", "21:00,22:30", "12:15,13:00", "12:00,13:45",
            "12:00:01,13:00", "12:00,13:00:00.000000001"})
    void rejectsBadRangesAndTimesOffTheHalfHour(String start, String end) {
        assertThrows(IllegalArgumentException.class, () -> closure(start, end));
    }

    // making sure closures have every field filled out. all cases leave at least one field blank, so they all should reject
    @Test
    void rejectsMissingFields() {
        LocalTime nine = LocalTime.of(9, 0);
        LocalTime ten = LocalTime.of(10, 0);
        assertThrows(IllegalArgumentException.class, () -> new RoomClosure(" ", "R1", DAY, nine, ten));
        assertThrows(IllegalArgumentException.class, () -> new RoomClosure("c1", null, DAY, nine, ten));
        assertThrows(IllegalArgumentException.class, () -> new RoomClosure("c1", "R1", null, nine, ten));
        assertThrows(IllegalArgumentException.class, () -> new RoomClosure("c1", "R1", DAY, null, ten));
        assertThrows(IllegalArgumentException.class, () -> new RoomClosure("c1", "R1", DAY, nine, null));
    }

    // closure only blocks a period if theres an overlap with the same room, date, and times. an event that occurs right when a closure ends does not count
    @Test
    void overlapIsHalfOpenAndOnlyForTheSameRoomAndDate() {
        // closure for the test run runs 12:00-14:00 in R1
        RoomClosure closure = closure("12:00", "14:00");
        LocalTime noon = LocalTime.NOON;

        // actual overlaps (runs past the end, overhanging start, one fully inside the interval)
        assertTrue(closure.overlaps("R1", DAY, LocalTime.of(13, 0), LocalTime.of(15, 0)));
        assertTrue(closure.overlaps("R1", DAY, LocalTime.of(11, 0), LocalTime.of(12, 30)));
        assertTrue(closure.overlaps("R1", DAY, LocalTime.of(12, 30), LocalTime.of(13, 0)));

        // touching at either end is not an overlap
        assertFalse(closure.overlaps("R1", DAY, LocalTime.of(14, 0), LocalTime.of(15, 0)));
        assertFalse(closure.overlaps("R1", DAY, LocalTime.of(11, 0), noon));

        // times would clash, but different room/day, so it doesn't count
        assertFalse(closure.overlaps("R2", DAY, noon, LocalTime.of(13, 0)));
        assertFalse(closure.overlaps("R1", DAY.plusDays(1), noon, LocalTime.of(13, 0)));
    }

    // when room, date, start, and end all match, the closures are considered the same. the ID of the closure doesn't matter, so a duplicate will still be seen
    // changing any of the fields makes the closures different.
    @Test
    void samePeriodIgnoresTheId() {
        RoomClosure first = closure("12:00", "14:00");
        assertTrue(first.samePeriod(new RoomClosure("other", "R1", DAY, LocalTime.NOON, LocalTime.of(14, 0))));
        assertFalse(first.samePeriod(new RoomClosure("other", "R1", DAY, LocalTime.NOON, LocalTime.of(14, 30))));
        assertFalse(first.samePeriod(new RoomClosure("other", "R2", DAY, LocalTime.NOON, LocalTime.of(14, 0))));
    }
}