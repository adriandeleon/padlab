package dev.padlab;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SettingsTest {

    @TempDir
    Path dir;

    private Settings load(String text) throws IOException {
        Path f = dir.resolve("s.properties");
        Files.writeString(f, text);
        return Settings.load(f);
    }

    @Test
    void startsWithDefaultsAndWritesNothing() throws IOException {
        Path f = dir.resolve("none.properties");
        assertEquals(Settings.DEFAULTS, Settings.load(f));
        assertFalse(Files.exists(f));
    }

    @Test
    void readsBackWhatItSaved() throws IOException {
        Settings s = new Settings(1300, 700, true, true, Settings.View.GRAPH, Settings.SideTab.TOUCHPAD,
                0.125, 20, true, 0, 1);
        Path f = dir.resolve("new/settings.properties");
        Locale before = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);       // which writes 0,125
        try {
            s.save(f);
        } finally {
            Locale.setDefault(before);
        }
        assertEquals(s, Settings.load(f));
        Settings.DEFAULTS.save(f);
        assertEquals(Settings.DEFAULTS, Settings.load(f));
    }

    @Test
    void usesTheDefaultForAnythingItCannotUse() throws IOException {
        assertEquals(Settings.DEFAULTS, load("""
                window.width = 10
                window.height = NaN
                window.maximized = maybe
                view = sideways
                tab =
                deadZone = 0.9
                graph.seconds = 7
                rumble.low = lots
                rumble.high = -1
                something.else = 1
                """));
        assertEquals(0.2, load("deadZone=0.2\ngraph.seconds = x").deadZone(), "the rest still counts");
        assertThrows(IOException.class, () -> load("view = \\uZZZZ"));
    }
}
