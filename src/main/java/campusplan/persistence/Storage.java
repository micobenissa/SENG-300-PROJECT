package campusplan.persistence;

import campusplan.domain.AppState;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

public interface Storage {
    AppState load() throws IOException;
    void save(AppState state) throws IOException;

    /** The backup the last save made of an earlier-format file, if it made one. Most saves make none. */
    default Optional<Path> lastBackup() {
        return Optional.empty();
    }
}