package dev.padlab;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The saved tests, one file each. */
public final class TestHistory {

    /** A saved test and its file. */
    public record Entry(Path file, SavedTest test) {
    }

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT);

    private final Path folder;
    private Entry last;             // the last one saved since PadLab started

    public TestHistory(Path folder) {
        this.folder = folder;
    }

    public static TestHistory inSettings() {
        return new TestHistory(SettingsFolder.path().resolve("tests"));
    }

    /** Every test of the same model as this one, newest first. Files that can't be read are left out. */
    public List<Entry> of(SavedTest like) throws IOException {
        List<Entry> found = new ArrayList<>();
        if (!Files.isDirectory(folder)) return found;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.properties")) {
            for (Path f : files) {
                try {
                    SavedTest t = SavedTest.read(f);
                    if (t.sameModel(like)) found.add(new Entry(f, t));
                } catch (IOException e) {
                    System.err.println("Skipped a saved test: " + e.getMessage());
                }
            }
        }
        found.sort(Comparator.comparing((Entry e) -> e.test().time()).reversed());
        return found;
    }

    public Entry save(SavedTest test) throws IOException {
        String name = test.time().format(NAME);
        Path file = folder.resolve(name + ".properties");
        for (int i = 2; Files.exists(file); i++) file = folder.resolve(name + "-" + i + ".properties");
        SettingsFolder.write(file, test.lines());
        return last = new Entry(file, test);
    }

    /** The last test saved since PadLab started, if it holds these same results; otherwise null. */
    public Entry justSaved(SavedTest now) {
        return last != null && last.test().sameResults(now) ? last : null;
    }

    public void delete(Entry entry) throws IOException {
        Files.deleteIfExists(entry.file());
        // By file: the numbers in it are rounded, so the results differ slightly from those in memory
        if (last != null && entry.file().equals(last.file())) last = null;
    }
}
