package campusplan.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import campusplan.domain.AppState;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.DraftEvent;
import campusplan.domain.EventStatus;


/** The versioned save format, migration of unchanged P2 files and the backup before the first save (CR-01). */
class MigrationTest {
    private static final Path P2_SAMPLE = Path.of("sample-data", "p2-sample.json");
    @TempDir Path directory;

    // copy the P2 sample to the temporary directory and return the path to the copy
    private Path copyOfP2Sample() throws IOException {
        Path file = directory.resolve("campusplan.json");
        Files.copy(P2_SAMPLE, file);
        return file;
    }

    // count the number of files in the temporary directory
    private long filesInDirectory() throws IOException {
        try (var files = Files.list(directory)) {
            return files.count();
        }
    }

    // the P2 sample loads without edits, keeping IDs and responses, with no closures or history
    @Test
    void theP2SampleLoadsWithoutEditsKeepingIdsAndResponsesWithNoClosuresOrHistory() throws IOException {
        Path file = copyOfP2Sample();
        byte[] original = Files.readAllBytes(file);
        JsonStorage storage = new JsonStorage(file);
        assertTrue(storage.usesEarlierFormat());

        AppState state = storage.load();

        assertEquals(12, state.students().size());
        assertEquals(6, state.rooms().size());
        assertEquals(List.of("E1", "E2", "E3"), state.events().stream().map(DraftEvent::id).toList());
        DraftEvent scheduled = state.events().getFirst();
        assertEquals(EventStatus.SCHEDULED, scheduled.status());
        assertEquals("R1", scheduled.roomId());
        assertEquals(LocalTime.NOON, scheduled.startTime());
        assertEquals(AttendanceResponse.ACCEPTED, scheduled.responses().get("S1"));
        assertEquals(AttendanceResponse.ACCEPTED, scheduled.responses().get("S2"));
        assertEquals(AttendanceResponse.DECLINED, scheduled.responses().get("S3"));
        assertEquals(AttendanceResponse.PENDING, scheduled.responses().get("S4"));
        assertTrue(state.closures().isEmpty());
        assertTrue(state.reschedulingHistory().isEmpty());
        // loading migrates in memory only
        assertArrayEquals(original, Files.readAllBytes(file));
        assertEquals(1, filesInDirectory());
    }

    // the first save backs up the original and writes the new format once, later saves make no more backups
    @Test
    void theFirstSaveBacksUpTheOriginalAndWritesTheNewFormatOnce() throws IOException {
        Path file = copyOfP2Sample();
        byte[] original = Files.readAllBytes(file);
        JsonStorage storage = new JsonStorage(file);
        AppState state = storage.load();

        storage.save(state);

        Path backup = directory.resolve("campusplan.json" + JsonStorage.BACKUP_SUFFIX);
        assertEquals(backup, storage.lastBackup().orElseThrow());
        assertArrayEquals(original, Files.readAllBytes(backup));
        String saved = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(saved.contains("\"version\" : 3"));
        assertTrue(saved.contains("\"closures\" : [ ]"));
        assertTrue(saved.contains("\"reschedulingHistory\" : [ ]"));
        assertFalse(storage.usesEarlierFormat());
        assertEquals(state, new JsonStorage(file).load());

        // the file is in the new format now, so later saves make no more backups
        storage.save(state);
        assertTrue(storage.lastBackup().isEmpty());
        assertEquals(2, filesInDirectory());
        assertArrayEquals(original, Files.readAllBytes(backup));
    }

    // if a backup already exists, it is never overwritten, and the new backup gets a suffix
     @Test
    void anExistingBackupIsNeverOverwritten() throws IOException {
        Path file = copyOfP2Sample();
        Path older = directory.resolve("campusplan.json" + JsonStorage.BACKUP_SUFFIX);
        Files.writeString(older, "an older backup");
        JsonStorage storage = new JsonStorage(file);
        storage.save(storage.load());
        assertEquals("an older backup", Files.readString(older));
        assertEquals(directory.resolve("campusplan.json" + JsonStorage.BACKUP_SUFFIX + "-2"),
                storage.lastBackup().orElseThrow());
        assertArrayEquals(Files.readAllBytes(P2_SAMPLE), Files.readAllBytes(storage.lastBackup().orElseThrow()));
    }

    //tests that if a backup fails, the save is stopped and the original file is left in place
     @Test
    void aFailedBackupStopsTheSaveAndLeavesTheOriginalInPlace() throws IOException {
        Path file = copyOfP2Sample();
        byte[] original = Files.readAllBytes(file);
        JsonStorage failing = new JsonStorage(file) {
            @Override protected void copyBackup(Path source, Path backup) throws IOException {
                throw new IOException("Simulated full disk");
            }
        };
        AppState state = failing.load();
        IOException error = assertThrows(IOException.class, () -> failing.save(state));
        assertTrue(error.getMessage().contains("backup"));
        assertTrue(error.getMessage().contains("Previous data was kept"));
        assertArrayEquals(original, Files.readAllBytes(file));
        assertTrue(failing.lastBackup().isEmpty());
        assertEquals(1, filesInDirectory()); // no backup and no leftover temporary file
        assertTrue(failing.usesEarlierFormat());
    }

    //tests that if a replacement fails after the backup, the save is stopped and the original file is left in place
    @Test
    void aFailedReplacementAfterTheBackupStillKeepsTheOriginal() throws IOException {
        Path file = copyOfP2Sample();
        byte[] original = Files.readAllBytes(file);
        JsonStorage failing = new JsonStorage(file) {
            @Override protected void replaceFile(Path temporary) throws IOException {
                throw new IOException("Simulated disk failure");
            }
        };
        assertThrows(IOException.class, () -> failing.save(failing.load()));
        assertArrayEquals(original, Files.readAllBytes(file));
        assertEquals(failing.load(), new JsonStorage(P2_SAMPLE).load());
    }

    //tests that if a P2 file is broken, the error is reported and the file is not overwritten
    @Test
    void aP2FileThatCannotBeMigratedReportsAnErrorAndIsNotOverwritten() throws IOException {
        Path file = directory.resolve("campusplan.json");
        String valid = Files.readString(P2_SAMPLE, StandardCharsets.UTF_8);
        for (String broken : List.of(valid.replace("\"roomId\" : \"R1\"", "\"roomId\" : \"R99\""),
                valid.replace("\"S1\" : \"ACCEPTED\"", "\"S1\" : \"MAYBE\""),
                valid.substring(0, valid.length() / 2))) {
            assertNotEquals(valid, broken);
            Files.writeString(file, broken);
            JsonStorage storage = new JsonStorage(file);
            IOException error = assertThrows(IOException.class, storage::load);
            assertTrue(error.getMessage().contains("The file was not changed"));
            // a save cannot replace a file it could not read
            assertThrows(IOException.class, () -> storage.save(AppState.empty()));
            assertEquals(broken, Files.readString(file));
            assertEquals(1, filesInDirectory());
        }
    }

    //tests that if a P2 file is broken, the error message indicates it was from the earlier format
     @Test
    void aMigrationErrorSaysItCameFromTheEarlierFormat() throws IOException {
        Path file = directory.resolve("campusplan.json");
        Files.writeString(file, Files.readString(P2_SAMPLE).replace("\"roomId\" : \"R1\"", "\"roomId\" : \"R99\""));
        IOException error = assertThrows(IOException.class, () -> new JsonStorage(file).load());
        assertTrue(error.getMessage().contains("migration from the earlier format failed"));
        assertTrue(error.getMessage().contains("unknown room"));
    }

    //tests that if a P2 file has an unknown version, the error is reported and the file is not overwritten
    @Test
    void unknownVersionsAreRejectedAndLeftAlone() throws IOException {
        Path file = copyOfP2Sample();
        JsonStorage storage = new JsonStorage(file);
        storage.save(storage.load());
        String current = Files.readString(file);
        for (String version : List.of("4", "2", "0", "\"3\"", "3.0", "null")) {
            String changed = current.replace("\"version\" : 3", "\"version\" : " + version);
            assertNotEquals(current, changed);
            Files.writeString(file, changed);
            IOException error = assertThrows(IOException.class, storage::load);
            assertTrue(error.getMessage().contains("version"), version);
            assertEquals(changed, Files.readString(file));
        }
    }

    //tests that if a versioned file is missing its closures or history, the error is reported and the file is not overwritten
    @Test
    void aVersionedFileMustContainItsClosuresAndHistory() throws IOException {
        Path file = copyOfP2Sample();
        JsonStorage storage = new JsonStorage(file);
        storage.save(storage.load());
        String current = Files.readString(file);
        Files.writeString(file, current.replace("\"closures\" : [ ],", ""));
        assertThrows(IOException.class, storage::load);
        Files.writeString(file, current.replace("\"closures\" : [ ]", "\"closures\" : null"));
        assertThrows(IOException.class, storage::load);
    }

    //tests that if a P1 file is missing, it is treated as an empty state and a new file is written in the new format
    @Test
    void p1FilesAndMissingFilesStillLoad() throws IOException {
        AppState seed = new JsonStorage(Path.of("sample-data", "seed.json")).load();
        assertEquals(12, seed.students().size());
        assertTrue(seed.closures().isEmpty());
        JsonStorage missing = new JsonStorage(directory.resolve("none.json"));
        assertFalse(missing.usesEarlierFormat());
        assertTrue(missing.load().isEmpty());
        // a brand new file is written in the new format straight away, with nothing to back up
        missing.save(seed);
        assertTrue(missing.lastBackup().isEmpty());
        assertFalse(missing.usesEarlierFormat());
        assertEquals(1, filesInDirectory());
    }

    // the P3 sample is already in the new format, with closures, history and a flagged event
     @Test
    void theP3SampleIsAlreadyInTheNewFormatWithClosuresHistoryAndAFlaggedEvent() throws IOException {
        JsonStorage storage = new JsonStorage(Path.of("sample-data", "p3-sample.json"));
        assertFalse(storage.usesEarlierFormat());
        AppState p3 = storage.load();
        AppState p2 = new JsonStorage(P2_SAMPLE).load();
        // it was made from the P2 sample, so the people, rooms and event IDs are the same
        assertEquals(p2.students(), p3.students());
        assertEquals(p2.rooms(), p3.rooms());
        assertEquals(List.of("E1", "E2", "E3"), p3.events().stream().map(DraftEvent::id).toList());
        assertEquals(4, p3.closures().size());
        assertEquals(1, p3.reschedulingHistory().size());
        DraftEvent moved = p3.events().getFirst();
        assertEquals("R2", moved.roomId());
        assertEquals("R1", p3.historyOf("E1").getFirst().oldRoomId());
        // the move was room-only, so the P2 responses are still there
        assertEquals(p2.events().getFirst().responses(), moved.responses());
        // two overlapping closures of its new room both touch it
        assertTrue(p3.needsReplan(moved));
        assertEquals(2, p3.closuresAffecting(moved).size());
    }

}