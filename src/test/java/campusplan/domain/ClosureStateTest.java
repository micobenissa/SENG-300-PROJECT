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

/** A closure uses the same interval rules as availability (CR-01). */
class RoomClosureTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    private static RoomClosure closure(String start, String end) {
        return new RoomClosure("c1", "R1", DAY, LocalTime.parse(start), LocalTime.parse(end));
    }

    @ParameterizedTest
    @CsvSource({"08:00,08:30", "08:00,22:00", "21:30,22:00", "12:00,14:00"})
    void acceptsIntervalsOnTheOpeningHourEdges(String start, String end) {
        RoomClosure closure = closure(start, end);
        assertEquals(LocalTime.parse(start), closure.start());
        assertEquals(LocalTime.parse(end), closure.end());
    }

    @ParameterizedTest
    @CsvSource({"12:00,12:00", "14:00,12:00", "07:30,09:00", "21:00,22:30", "12:15,13:00", "12:00,13:45",
            "12:00:01,13:00", "12:00,13:00:00.000000001"})
    void rejectsBadRangesAndTimesOffTheHalfHour(String start, String end) {
        assertThrows(IllegalArgumentException.class, () -> closure(start, end));
    }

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

    @Test
    void overlapIsHalfOpenAndOnlyForTheSameRoomAndDate() {
        RoomClosure closure = closure("12:00", "14:00");
        LocalTime noon = LocalTime.NOON;
        assertTrue(closure.overlaps("R1", DAY, LocalTime.of(13, 0), LocalTime.of(15, 0)));
        assertTrue(closure.overlaps("R1", DAY, LocalTime.of(11, 0), LocalTime.of(12, 30)));
        assertTrue(closure.overlaps("R1", DAY, LocalTime.of(12, 30), LocalTime.of(13, 0)));
        // touching at either end is not an overlap
        assertFalse(closure.overlaps("R1", DAY, LocalTime.of(14, 0), LocalTime.of(15, 0)));
        assertFalse(closure.overlaps("R1", DAY, LocalTime.of(11, 0), noon));
        assertFalse(closure.overlaps("R2", DAY, noon, LocalTime.of(13, 0)));
        assertFalse(closure.overlaps("R1", DAY.plusDays(1), noon, LocalTime.of(13, 0)));
    }

    @Test
    void samePeriodIgnoresTheId() {
        RoomClosure first = closure("12:00", "14:00");
        assertTrue(first.samePeriod(new RoomClosure("other", "R1", DAY, LocalTime.NOON, LocalTime.of(14, 0))));
        assertFalse(first.samePeriod(new RoomClosure("other", "R1", DAY, LocalTime.NOON, LocalTime.of(14, 30))));
        assertFalse(first.samePeriod(new RoomClosure("other", "R2", DAY, LocalTime.NOON, LocalTime.of(14, 0))));
    }
}