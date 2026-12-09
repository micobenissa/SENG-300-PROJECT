package campusplan.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.io.TempDir;

/** The versioned save format, migration of unchanged P2 files and the backup before the first save (CR-01). */
class MigrationTest {
    private static final Path P2_SAMPLE = Path.of("sample-data", "p2-sample.json");
    @TempDir Path directory;

    private Path copyOfP2Sample() throws IOException {
        Path file = directory.resolve("campusplan.json");
        Files.copy(P2_SAMPLE, file);
        return file;
    }

    private long filesInDirectory() throws IOException {
        try (var files = Files.list(directory)) {
            return files.count();
        }
    }
}