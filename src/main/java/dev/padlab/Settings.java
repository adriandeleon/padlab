package dev.padlab;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * What PadLab remembers between runs, kept as "name = value" lines.
 *
 * @param width     size of the window when it isn't maximized
 * @param deadZone  0..{@link #MAX_DEAD_ZONE}
 * @param lowMotor  rumble strength, 0..1
 */
public record Settings(double width, double height, boolean maximized, boolean alwaysOnTop,
                       View view, SideTab tab, double deadZone, int graphSeconds, boolean graphZoom,
                       double lowMotor, double highMotor) {

    public enum View { CONTROLLER, GRAPH, RAW }

    public enum SideTab { STICKS, BUTTONS, MOTION, TOUCHPAD, RUMBLE }

    public static final double MIN_WIDTH = 900, MIN_HEIGHT = 500, MAX_DEAD_ZONE = 0.30;
    /** The graph's choices of how much time it shows. */
    public static final List<Integer> GRAPH_SECONDS = List.of(2, 5, 10, 20);

    public static final Settings DEFAULTS = new Settings(1140, 660, false, false,
            View.CONTROLLER, SideTab.STICKS, 0.08, 5, false, 0.6, 0.6);

    public static Path file() {
        return SettingsFolder.path().resolve("settings.properties");
    }

    /** Reads the file. Anything missing or out of range, such as after editing it by hand, gets its default. */
    public static Settings load(Path file) throws IOException {
        Properties p = new Properties();
        if (Files.isRegularFile(file)) {
            try (Reader in = Files.newBufferedReader(file)) {
                p.load(in);
            } catch (IllegalArgumentException e) {      // a broken \\u escape
                throw new IOException(e);
            }
        }
        Settings d = DEFAULTS;
        int seconds = (int) number(p, "graph.seconds", 0, 1000, d.graphSeconds);
        return new Settings(
                number(p, "window.width", MIN_WIDTH, 100_000, d.width),
                number(p, "window.height", MIN_HEIGHT, 100_000, d.height),
                flag(p, "window.maximized", d.maximized),
                flag(p, "window.alwaysOnTop", d.alwaysOnTop),
                choice(p, "view", View.class, d.view),
                choice(p, "tab", SideTab.class, d.tab),
                number(p, "deadZone", 0, MAX_DEAD_ZONE, d.deadZone),
                GRAPH_SECONDS.contains(seconds) ? seconds : d.graphSeconds,
                flag(p, "graph.zoom", d.graphZoom),
                number(p, "rumble.low", 0, 1, d.lowMotor),
                number(p, "rumble.high", 0, 1, d.highMotor));
    }

    public void save(Path file) throws IOException {
        SettingsFolder.write(file, List.of(
                "# PadLab settings. PadLab rewrites this file; delete it to go back to the defaults.",
                "window.width = " + Math.round(width),
                "window.height = " + Math.round(height),
                "window.maximized = " + maximized,
                "window.alwaysOnTop = " + alwaysOnTop,
                "view = " + name(view),
                "tab = " + name(tab),
                "deadZone = " + decimals(deadZone),
                "graph.seconds = " + graphSeconds,
                "graph.zoom = " + graphZoom,
                "rumble.low = " + decimals(lowMotor),
                "rumble.high = " + decimals(highMotor)));
    }

    private static String decimals(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private static String name(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static double number(Properties p, String key, double min, double max, double otherwise) {
        try {
            double v = Double.parseDouble(p.getProperty(key, ""));
            return v >= min && v <= max ? v : otherwise;
        } catch (NumberFormatException e) {
            return otherwise;
        }
    }

    private static boolean flag(Properties p, String key, boolean otherwise) {
        String v = p.getProperty(key, "").strip();
        return v.equalsIgnoreCase("true") || !v.equalsIgnoreCase("false") && otherwise;
    }

    private static <E extends Enum<E>> E choice(Properties p, String key, Class<E> type, E otherwise) {
        for (E e : type.getEnumConstants()) {
            if (e.name().equalsIgnoreCase(p.getProperty(key, "").strip())) return e;
        }
        return otherwise;
    }
}
