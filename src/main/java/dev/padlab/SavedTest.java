package dev.padlab;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/**
 * One controller's results, kept to compare with a later test. Tests that weren't run are null,
 * or for buttons absent, so they're never taken for good or bad results.
 *
 * @param note       what the user wrote about it, or ""
 * @param driftLeft  furthest the left stick rested from the centre, 0..1
 * @param pollingHz  reports per second
 * @param peakLeft   furthest the left trigger was pressed, 0..1; null if it wasn't pressed at least halfway
 * @param travelLeft  result of the left trigger's slow pulls
 * @param chatter    for each button that was pressed, by SDL_GamepadButton, how many presses were chatter
 */
public record SavedTest(LocalDateTime time, String note, String controller, String vidPid,
                        Double driftLeft, Double driftRight, Circle circleLeft, Circle circleRight,
                        Double pollingHz, Double peakLeft, Double peakRight,
                        Travel travelLeft, Travel travelRight, Map<Integer, Integer> chatter) {

    /** A stick's circularity: average error, shortest reach and share of directions covered, all 0..1. */
    public record Circle(double error, double shortest, double coverage) {
        private static Circle of(CircularityTest c) {
            return c.coverage() == 0 ? null : new Circle(c.averageError(), c.minReach(), c.coverage());
        }
    }

    /**
     * A trigger's slow pulls.
     *
     * @param digital it only reports 0 or 1
     * @param skipped share of the travel it never reported, 0..1
     * @param flats   places where it stopped for a moment
     * @param rest    where it rested after being let go, 0..1
     */
    public record Travel(boolean digital, double skipped, int jumps, int flats, double rest) {
        private static Travel of(TriggerResult r) {
            return r == null ? null : new Travel(r.digital(), r.skipped(), r.jumps(), r.flats().size(), r.rest());
        }

        public boolean smooth() {
            return digital || skipped == 0 && jumps == 0 && flats == 0;
        }
    }

    public SavedTest {
        chatter = Map.copyOf(chatter);
    }

    public static SavedTest of(TestReport r, String note) {
        Map<Integer, Integer> chatter = new TreeMap<>();
        for (int b = 0; b < GamepadState.BUTTON_COUNT; b++) {
            if (r.buttons().tested(b)) chatter.put(b, r.buttons().chatter(b));
        }
        DriftResult d = r.drift();
        return new SavedTest(r.time().truncatedTo(ChronoUnit.SECONDS), clean(note), clean(r.pad().name()), r.pad().vidPid(),
                d == null ? null : d.left(), d == null ? null : d.right(),
                Circle.of(r.circleL()), Circle.of(r.circleR()),
                r.rate() == null ? null : r.rate().hz(), pressed(r.peakL()), pressed(r.peakR()),
                Travel.of(r.travelL()), Travel.of(r.travelR()), chatter);
    }

    private static Double pressed(double peak) {
        return peak >= ButtonTest.TRIGGER_TESTED ? peak : null;
    }

    private static String clean(String text) {
        return text.replaceAll("[\\s\\p{Cntrl}]+", " ").strip();
    }

    /** Whether any test was run. */
    public boolean hasResults() {
        return driftLeft != null || circleLeft != null || circleRight != null || pollingHz != null
                || peakLeft != null || peakRight != null || travelLeft != null || travelRight != null || !chatter.isEmpty();
    }

    /** Whether both are from the same model. Two controllers of one model can't be told apart. */
    public boolean sameModel(SavedTest other) {
        // Some devices have no USB ID; mapping a device can change its name, so that's the second choice
        return vidPid.equals(other.vidPid) && (!vidPid.equals("0000:0000") || controller.equals(other.controller));
    }

    /** Whether both hold the same results of the same model, whenever they were saved. */
    public boolean sameResults(SavedTest other) {
        return sameModel(other) && results().equals(other.results());
    }

    private SavedTest results() {
        return new SavedTest(LocalDateTime.MIN, "", "", "", driftLeft, driftRight, circleLeft, circleRight,
                pollingHz, peakLeft, peakRight, travelLeft, travelRight, chatter);
    }

    // ------------------------------------------------------------------ file

    /** The results as "name = value" lines, leaving out tests that weren't run. */
    public List<String> lines() {
        List<String> l = new ArrayList<>();
        l.add("# Test results saved by PadLab");
        l.add("time = " + time);
        l.add("note = " + note.replace("\\", "\\\\"));
        l.add("controller = " + controller.replace("\\", "\\\\"));
        l.add("usbId = " + vidPid);
        add(l, "drift.left", driftLeft);
        add(l, "drift.right", driftRight);
        add(l, "circularity.left", circleLeft);
        add(l, "circularity.right", circleRight);
        add(l, "polling.hz", pollingHz);
        add(l, "trigger.left", peakLeft);
        add(l, "trigger.right", peakRight);
        add(l, "travel.left", travelLeft);
        add(l, "travel.right", travelRight);
        new TreeMap<>(chatter).forEach((b, n) -> l.add("button." + b + ".chatter = " + n));
        return l;
    }

    private static void add(List<String> l, String key, Double v) {
        if (v != null) l.add(key + " = " + number(v));
    }

    private static void add(List<String> l, String key, Circle c) {
        if (c == null) return;
        l.add(key + ".error = " + number(c.error));
        l.add(key + ".shortest = " + number(c.shortest));
        l.add(key + ".coverage = " + number(c.coverage));
    }

    private static void add(List<String> l, String key, Travel t) {
        if (t == null) return;
        l.add(key + ".digital = " + t.digital);
        l.add(key + ".skipped = " + number(t.skipped));
        l.add(key + ".jumps = " + t.jumps);
        l.add(key + ".flats = " + t.flats);
        l.add(key + ".rest = " + number(t.rest));
    }

    private static String number(double v) {
        return String.format(Locale.ROOT, "%.5f", v);
    }

    public static SavedTest read(Path file) throws IOException {
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file)) {
            p.load(in);
            Map<Integer, Integer> chatter = new TreeMap<>();
            for (int b = 0; b < GamepadState.BUTTON_COUNT; b++) {
                String n = p.getProperty("button." + b + ".chatter");
                if (n != null) chatter.put(b, Integer.valueOf(n.strip()));
            }
            String time = p.getProperty("time");
            if (time == null) throw new IOException("no time in " + file);
            return new SavedTest(LocalDateTime.parse(time.strip()), clean(p.getProperty("note", "")),
                    clean(p.getProperty("controller", "")), p.getProperty("usbId", "").strip(),
                    number(p, "drift.left"), number(p, "drift.right"),
                    circle(p, "circularity.left"), circle(p, "circularity.right"),
                    number(p, "polling.hz"), number(p, "trigger.left"), number(p, "trigger.right"),
                    travel(p, "travel.left"), travel(p, "travel.right"), chatter);
        } catch (IllegalArgumentException | DateTimeParseException e) {       // edited by hand, or damaged
            throw new IOException("can't read " + file + ": " + e.getMessage(), e);
        }
    }

    private static Double number(Properties p, String key) {
        String v = p.getProperty(key);
        return v == null ? null : Double.valueOf(v.strip());
    }

    private static Travel travel(Properties p, String key) {
        Double skipped = number(p, key + ".skipped"), jumps = number(p, key + ".jumps"),
                flats = number(p, key + ".flats"), rest = number(p, key + ".rest");
        return skipped == null || jumps == null || flats == null || rest == null ? null
                : new Travel(Boolean.parseBoolean(p.getProperty(key + ".digital", "").strip()), skipped,
                jumps.intValue(), flats.intValue(), rest);
    }

    private static Circle circle(Properties p, String key) {
        Double error = number(p, key + ".error"), shortest = number(p, key + ".shortest"),
                coverage = number(p, key + ".coverage");
        return error == null || shortest == null || coverage == null ? null : new Circle(error, shortest, coverage);
    }
}
