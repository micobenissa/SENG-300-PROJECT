package campusplan.persistence;

import campusplan.application.CampusPlanService;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.DraftEvent;
import campusplan.domain.RescheduleRecord;
import campusplan.domain.RoomClosure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Service changes on a migrated P2 file, saved to a real JSON file and read back after a restart (CR-01, CR-02). */
class ClosureRestartTest {
    private static final Clock CLOCK = Clock.fixed(LocalDate.of(2026, 10, 20).atStartOfDay(ZoneOffset.UTC).toInstant(),
            ZoneOffset.UTC);
    @TempDir Path directory;

    private Path copyOfP2Sample() throws IOException {
        Path file = directory.resolve("campusplan.json");
        Files.copy(Path.of("sample-data", "p2-sample.json"), file);
        return file;
    }

    @Test
    void closuresHistoryAndCurrentResponsesSurviveARestart() throws IOException {
        Path file = copyOfP2Sample();
        CampusPlanService first = new CampusPlanService(new JsonStorage(file), CLOCK);
        LocalDate day = LocalDate.of(2026, 10, 24);
        // E1 is in Cedar 101 (R1) 12:00-14:00 with a whiteboard. Close the room for part of it.
        RoomClosure closure = first.addClosure("R1", day, LocalTime.of(13, 0), LocalTime.of(15, 0));
        first.addClosure("R4", day, LocalTime.of(8, 0), LocalTime.of(9, 0));
        assertTrue(first.needsReplan("E1"));
        // Maple 202 (R2) also has a whiteboard and 12 seats: a room-only move keeps the responses.
        first.confirmReplacement(first.previewReplacement("E1", "R2", day, LocalTime.NOON));
        first.recordResponse("E1", "S4", AttendanceResponse.DECLINED);
        first.save();
        assertTrue(first.lastBackup().isPresent());

        CampusPlanService second = new CampusPlanService(new JsonStorage(file), CLOCK);
        assertEquals(first.state(), second.state());
        assertEquals(2, second.closures().size());
        assertTrue(second.closures().contains(closure));
        DraftEvent moved = second.event("E1");
        assertEquals("R2", moved.roomId());
        assertEquals(AttendanceResponse.ACCEPTED, moved.responses().get("S1"));
        assertEquals(AttendanceResponse.DECLINED, moved.responses().get("S3"));
        assertEquals(AttendanceResponse.DECLINED, moved.responses().get("S4"));
        List<RescheduleRecord> history = second.reschedulingHistory("E1");
        assertEquals(1, history.size());
        assertEquals("R1", history.getFirst().oldRoomId());
        assertEquals(LocalTime.NOON, history.getFirst().oldStart());
        assertEquals(AttendanceResponse.PENDING, history.getFirst().oldResponses().get("S4"));
        assertFalse(second.needsReplan("E1"));
        // undo history is not saved, as before
        assertFalse(second.canUndo());
    }

    @Test
    void theFlagIsWorkedOutAgainAfterARestartAndSavingAfterUndoKeepsTheRestoredPlan() throws IOException {
        Path file = copyOfP2Sample();
        CampusPlanService first = new CampusPlanService(new JsonStorage(file), CLOCK);
        LocalDate day = LocalDate.of(2026, 10, 24);
        first.addClosure("R1", day, LocalTime.NOON, LocalTime.of(13, 0));
        first.confirmReplacement(first.previewReplacement("E1", "R2", day, LocalTime.NOON));
        first.undo(); // back in the closed room
        first.save();

        CampusPlanService second = new CampusPlanService(new JsonStorage(file), CLOCK);
        assertEquals("R1", second.event("E1").roomId());
        assertTrue(second.reschedulingHistory("E1").isEmpty());
        assertTrue(second.needsReplan("E1"));
        assertEquals(List.of("E1"), second.eventsNeedingReplan().stream().map(DraftEvent::id).toList());
        assertFalse(Files.readString(file).contains("NEEDS_REPLAN")); // the flag itself is never stored
    }
}
