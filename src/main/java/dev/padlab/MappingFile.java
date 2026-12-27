package dev.padlab;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The mappings made in PadLab, one per line in the format of SDL's gamecontrollerdb.txt, so the
 * file also works in other SDL apps, and lines from elsewhere can be added to it by hand.
 */
public final class MappingFile {

    private static final String HEADER = "# Controller mappings made in PadLab, in SDL's gamecontrollerdb.txt format";

    private final Path path;

    public MappingFile(Path path) {
        this.path = path;
    }

    /** The file in the user's settings folder, which may not exist yet. */
    public static MappingFile inSettings() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Path home = Path.of(System.getProperty("user.home"));
        Path dir;
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            dir = (appData == null || appData.isBlank() ? home.resolve("AppData/Roaming") : Path.of(appData)).resolve("PadLab");
        } else if (os.contains("mac")) {
            dir = home.resolve("Library/Application Support/PadLab");
        } else {
            String config = System.getenv("XDG_CONFIG_HOME");
            // The XDG spec says to ignore relative paths
            dir = (config == null || !config.startsWith("/") ? home.resolve(".config") : Path.of(config)).resolve("padlab");
        }
        return new MappingFile(dir.resolve("gamecontrollerdb.txt"));
    }

    public Path path() {
        return path;
    }

    public boolean exists() {
        return Files.isRegularFile(path);
    }

    private List<String> read() throws IOException {
        return exists() ? new ArrayList<>(Files.readAllLines(path)) : new ArrayList<>();
    }

    /** Whether there is a mapping for the device in the file. */
    public boolean contains(MappingKey key) throws IOException {
        return read().stream().anyMatch(key::matches);
    }

    /** Adds a mapping for the device, in place of any it had. */
    public void put(MappingKey key, String line) throws IOException {
        List<String> lines = read();
        if (lines.isEmpty()) lines.add(HEADER);
        lines.removeIf(key::matches);
        lines.add(line);
        write(lines);
    }

    /** Removes the device's mapping. Other lines stay as they are. */
    public void remove(MappingKey key) throws IOException {
        List<String> lines = read();
        if (lines.removeIf(key::matches)) write(lines);
    }

    /** Through a temporary file, so a crash halfway can't lose the mappings that were there. */
    private void write(List<String> lines) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.write(temp, lines);
        try {
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
