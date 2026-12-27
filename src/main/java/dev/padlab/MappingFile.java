package dev.padlab;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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
        return new MappingFile(SettingsFolder.path().resolve("gamecontrollerdb.txt"));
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
        SettingsFolder.write(path, lines);
    }

    /** Removes the device's mapping. Other lines stay as they are. */
    public void remove(MappingKey key) throws IOException {
        List<String> lines = read();
        if (lines.removeIf(key::matches)) SettingsFolder.write(path, lines);
    }
}
