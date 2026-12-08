package campusplan.persistence;

import campusplan.domain.AppState;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Optional;

public class JsonStorage implements Storage {
    /** The data-format version this release writes. P1 and P2 files have no version field. */
    public static final int FORMAT_VERSION = 3;
    public static final String BACKUP_SUFFIX = ".p2-backup";
    private static final String VERSION_FIELD = "version";

    private final Path path;
    private Path lastBackup;
    private final JsonMapper mapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(MapperFeature.AUTO_DETECT_IS_GETTERS)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    public JsonStorage(Path path) {
        this.path = Objects.requireNonNull(path).toAbsolutePath().normalize();
    }

    @Override
    public AppState load() throws IOException {
        return read().state();
    }

    /**
     * True when the file exists and was written by P1 or P2, which did not record a format version.
     * Such a file loads normally and is backed up before the first save replaces it.
     */
    public boolean usesEarlierFormat() throws IOException {
        return Files.exists(path) && read().earlierFormat();
    }

    /** Where the original of an earlier-format file was copied by the last save, if that save made a backup. */
    @Override
    public Optional<Path> lastBackup() {
        return Optional.ofNullable(lastBackup);
    }

    private Loaded read() throws IOException {
        if (Files.notExists(path)) {
            return new Loaded(AppState.empty(), false);
        }
        boolean earlierFormat = false;
        try {
            JsonNode root = mapper.readValue(Files.readAllBytes(path), JsonNode.class);
            if (root == null || !root.isObject()) {
                throw new IOException("Expected a JSON object.");
            }
            ObjectNode data = (ObjectNode) root;
            JsonNode version = data.remove(VERSION_FIELD);
            earlierFormat = version == null;
            if (earlierFormat) {
                // P1 and P2 files have no version, closures or history. Everything else is read as it is,
                // so IDs and responses are kept exactly.
                if (!data.has("closures")) {
                    data.set("closures", mapper.createArrayNode());
                }
                if (!data.has("reschedulingHistory")) {
                    data.set("reschedulingHistory", mapper.createArrayNode());
                }
            } else if (!version.isInt() || version.intValue() != FORMAT_VERSION) {
                throw new IOException("Unsupported data-format version " + version
                        + ". This release reads version " + FORMAT_VERSION + " and files without a version.");
            }
            AppState result = mapper.treeToValue(data, AppState.class);
            if (result == null) {
                throw new IOException("Expected a JSON object.");
            }
            return new Loaded(result, earlierFormat);
        } catch (IOException | IllegalArgumentException ex) {
            throw new IOException("Cannot load " + path + ": "
                    + (earlierFormat ? "migration from the earlier format failed: " : "") + ex.getMessage()
                    + ". The file was not changed; restore a backup or choose another --data path.", ex);
        }
    }

    @Override
    public void save(AppState state) throws IOException {
        Objects.requireNonNull(state);
        lastBackup = null;
        // Check the current file before replacing it, including changes made outside the app.
        boolean backupNeeded = Files.exists(path) && read().earlierFormat();
        Files.createDirectories(path.getParent());
        // Keep the temporary file on the same filesystem so replacement can be atomic.
        Path temporary = Files.createTempFile(path.getParent(), ".campusplan-", ".tmp");
        try {
            ObjectNode document = mapper.createObjectNode();
            document.put(VERSION_FIELD, FORMAT_VERSION);
            document.setAll((ObjectNode) mapper.valueToTree(state));
            mapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), document);
            if (backupNeeded) {
                // The first save in the new format keeps the original P2 file beside it. If the copy
                // fails, the save stops here and the original is still in place.
                Path backup = freeBackupPath();
                try {
                    copyBackup(path, backup);
                } catch (IOException ex) {
                    throw new IOException("the backup of the original file could not be written ("
                            + ex.getMessage() + ")", ex);
                }
                lastBackup = backup;
            }
            replaceFile(temporary);
        } catch (IOException ex) {
            throw new IOException("Save failed for " + path + ". Previous data was kept: "
                    + ex.getMessage(), ex);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    // Never reuse a name, so an older backup is not overwritten either.
    private Path freeBackupPath() {
        String name = path.getFileName().toString();
        Path candidate = path.resolveSibling(name + BACKUP_SUFFIX);
        for (int i = 2; Files.exists(candidate); i++) {
            candidate = path.resolveSibling(name + BACKUP_SUFFIX + "-" + i);
        }
        return candidate;
    }

    protected void copyBackup(Path original, Path backup) throws IOException {
        Files.copy(original, backup);
    }

    protected void replaceFile(Path temporary) throws IOException {
        // A filesystem without atomic replacement reports an error rather than risking the old file.
        Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private record Loaded(AppState state, boolean earlierFormat) { }
}