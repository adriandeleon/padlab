package dev.padlab;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

/** Where PadLab keeps its files for each user: settings and controller mappings. */
public final class SettingsFolder {

    private SettingsFolder() {
    }

    /** The folder, which may not exist yet. */
    public static Path path() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Path home = Path.of(System.getProperty("user.home"));
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            return (appData == null || appData.isBlank() ? home.resolve("AppData/Roaming") : Path.of(appData)).resolve("PadLab");
        }
        if (os.contains("mac")) {
            return home.resolve("Library/Application Support/PadLab");
        }
        String config = System.getenv("XDG_CONFIG_HOME");
        // The XDG spec says to ignore relative paths
        return (config == null || !config.startsWith("/") ? home.resolve(".config") : Path.of(config)).resolve("padlab");
    }

    /** Writes through a temporary file, so a crash halfway can't lose what was there. */
    static void write(Path file, List<String> lines) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, lines);
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
