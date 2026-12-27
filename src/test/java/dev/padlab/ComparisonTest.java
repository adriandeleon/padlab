package dev.padlab;

import dev.padlab.Comparison.Change;
import dev.padlab.SavedTest.Circle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.padlab.GamepadState.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComparisonTest {

    private static final LocalDateTime TIME = LocalDateTime.of(2026, 12, 27, 12, 0, 5);
    private static final GamepadState PAD = new GamepadState(1, "Test Pad", "xbox360", 0x045e, 0x028e,
            new short[AXIS_COUNT], new boolean[BUTTON_COUNT], new boolean[BUTTON_COUNT], true, 2, -1, null, 0,
            new GamepadState.Finger[0]);

    private static SavedTest test(LocalDateTime time, String note, Double drift, Circle circle, Double hz, Double peak,
                                  Map<Integer, Integer> chatter) {
        return new SavedTest(time, note, "Test Pad", "045e:028e", drift, drift, circle, null, hz, peak, null, null, null, chatter);
    }

    private static SavedTest empty() {
        return test(TIME, "", null, null, null, null, Map.of());
    }

    private static Change change(Comparison c, String row) {
        return c.rows().stream().filter(r -> r.test().equals(row)).findFirst().orElseThrow().change();
    }

    @Test
    void saysWhichWayEachResultWent() {
        SavedTest a = test(TIME, "", 0.08, new Circle(0.05, 0.95, 1), 125.0, 0.97, Map.of(SOUTH, 3, EAST, 0, WEST, 2));
        SavedTest b = test(TIME, "", 0.02, new Circle(0.09, 0.90, 1), 1000.0, 1.0, Map.of(SOUTH, 0, EAST, 1, WEST, 5));
        Comparison c = Comparison.of(a, b, PAD);
        assertEquals(Change.BETTER, change(c, "Left stick drift"));
        assertEquals(Change.WORSE, change(c, "Left stick circularity error"));
        assertEquals(Change.WORSE, change(c, "Left stick shortest reach"));
        assertEquals(Change.BETTER, change(c, "Polling rate"));
        assertEquals(Change.BETTER, change(c, "LT furthest press"));
        assertEquals(Change.SAME, change(c, "Buttons that responded"));
        assertEquals(Change.BETTER, change(c, "A button"));
        assertEquals(Change.WORSE, change(c, "B button"));
        assertEquals(Change.SAME, change(c, "X button"), "chattered both times");
        assertEquals("3 worse, 5 better, 2 about the same", c.summary());
    }

    @Test
    void smallDifferencesAreTheSame() {
        SavedTest a = test(TIME, "", 0.018, new Circle(0.05, 0.95, 1), 250.0, 0.995, Map.of(SOUTH, 0));
        SavedTest b = test(TIME, "", 0.033, new Circle(0.06, 0.93, 1), 238.0, 1.0, Map.of(SOUTH, 0));
        Comparison c = Comparison.of(a, b, PAD);
        assertEquals(c.rows().size(), c.count(Change.SAME), c.markdown());
        // A button that works both times isn't worth a line of its own
        assertTrue(c.rows().stream().noneMatch(r -> r.test().equals("A button")));
    }

    @Test
    void missingResultsAreNeverBetterOrWorse() {
        SavedTest full = test(TIME, "", 0.3, new Circle(0.05, 0.6, 1), 125.0, 0.6, Map.of(SOUTH, 4, EAST, 0));
        for (Comparison c : List.of(Comparison.of(full, empty(), PAD), Comparison.of(empty(), full, PAD))) {
            assertEquals(c.rows().size(), c.count(Change.UNKNOWN), c.markdown());
        }
        assertTrue(Comparison.of(empty(), empty(), PAD).rows().isEmpty());
        assertFalse(empty().hasResults());

        // A button skipped the second time is pointed out, but may still work
        Comparison skipped = Comparison.of(full, test(TIME, "", null, null, null, null, Map.of(EAST, 0)), PAD);
        assertEquals(Change.UNKNOWN, change(skipped, "A button"));
        assertEquals(Change.UNKNOWN, change(skipped, "Buttons that responded"));
    }

    @Test
    void anOutlineWithGapsIsNotCompared() {
        SavedTest a = test(TIME, "", null, new Circle(0.05, 0.95, 1), null, null, Map.of());
        SavedTest b = test(TIME, "", null, new Circle(0.20, 0.60, 0.5), null, null, Map.of());
        Comparison c = Comparison.of(a, b, PAD);
        assertEquals(2, c.count(Change.UNKNOWN));
        assertTrue(c.rows().getFirst().after().contains("50% of directions"));
    }

    @Test
    void takesTheResultsFromAReport() {
        CircularityTest circle = new CircularityTest();
        circle.add(1, 0);
        ButtonTest buttons = new ButtonTest();
        buttons.record(SOUTH, true, 0);
        buttons.record(SOUTH, false, 50_000_000);
        buttons.record(SOUTH, true, 55_000_000);
        TestReport r = new TestReport(PAD, TIME.plusNanos(123), "1", "3", "Linux", new DriftResult(0.01, 0.02, 0.08),
                circle, new CircularityTest(), null, buttons, 0.3, 1, null,
                new TriggerResult(3, false, 1, 0.01, List.of(new TriggerResult.Range(0.3, 0.5)), 2, List.of()));
        SavedTest t = SavedTest.of(r, "  two\nlines ");
        assertEquals("two lines", t.note());
        assertEquals(TIME, t.time());
        assertEquals(0.02, t.driftRight());
        assertEquals(1.0 / 72, t.circleLeft().coverage());
        assertNull(t.circleRight());
        assertNull(t.pollingHz());
        assertNull(t.peakLeft(), "only brushed");
        assertEquals(1.0, t.peakRight());
        assertEquals(Map.of(SOUTH, 1), t.chatter());
        assertNull(t.travelLeft());
        assertEquals(new SavedTest.Travel(false, 0.2, 2, 0, 0.01), t.travelRight());
    }

    private static SavedTest travel(SavedTest.Travel t) {
        return new SavedTest(TIME, "", "Test Pad", "045e:028e", null, null, null, null, null, null, null, t, null, Map.of());
    }

    @Test
    void comparesSlowPulls() {
        SavedTest smooth = travel(new SavedTest.Travel(false, 0, 0, 0, 0.001));
        SavedTest worn = travel(new SavedTest.Travel(false, 0.15, 2, 1, 0.05));
        Comparison c = Comparison.of(smooth, worn, PAD);
        assertEquals(new Comparison.Row("LT slow pulls", "smooth", "skips 15%, 2 jumps, 1 stop", Change.WORSE), c.rows().getFirst());
        assertEquals(new Comparison.Row("LT rests at", "0.1%", "5.0%", Change.WORSE), c.rows().getLast());
        assertEquals(2, c.rows().size());
        assertEquals(2, Comparison.of(worn, smooth, PAD).count(Change.BETTER));
        assertEquals(2, Comparison.of(worn, worn, PAD).count(Change.SAME));
        assertEquals(2, Comparison.of(empty(), smooth, PAD).count(Change.UNKNOWN));
        assertEquals(Change.UNKNOWN, change(Comparison.of(smooth, travel(new SavedTest.Travel(true, 0, 0, 0, 0)), PAD), "LT slow pulls"));
    }

    @Test
    void keepsSlowPullsInTheFile(@TempDir Path dir) throws IOException {
        SavedTest t = travel(new SavedTest.Travel(false, 0.15, 2, 1, 0.05));
        assertEquals(t, SavedTest.read(new TestHistory(dir).save(t).file()));
        t = travel(new SavedTest.Travel(true, 0, 0, 0, 0));
        assertEquals(t, SavedTest.read(new TestHistory(dir).save(t).file()));
    }

    @Test
    void keepsTestsInFiles(@TempDir Path dir) throws IOException {
        TestHistory h = new TestHistory(dir.resolve("tests"));
        SavedTest old = test(TIME, "C:\\new = # \u201cfixed\u201d", 0.125, new Circle(0.05, 0.95, 1), 250.0, 0.5, Map.of(SOUTH, 2, 25, 0));
        SavedTest recent = test(TIME.plusDays(1), "", null, null, null, null, Map.of(EAST, 0));
        assertTrue(h.of(old).isEmpty());
        Locale locale = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            h.save(old);
            h.save(old);        // the same second
            h.save(recent);
        } finally {
            Locale.setDefault(locale);
        }
        Files.writeString(dir.resolve("tests/broken.properties"), "time = yesterday\n");
        Files.writeString(dir.resolve("tests/empty.properties"), "");
        assertEquals(List.of(recent, old, old), h.of(old).stream().map(TestHistory.Entry::test).toList());

        SavedTest other = new SavedTest(TIME, "", "Test Pad", "054c:0ce6", null, null, null, null, null, null, null, null, null, Map.of());
        assertTrue(h.of(other).isEmpty(), "another model");
        h.delete(h.of(old).getFirst());
        assertEquals(List.of(old, old), h.of(old).stream().map(TestHistory.Entry::test).toList());
    }

    @Test
    void knowsWhatWasJustSaved(@TempDir Path dir) throws IOException {
        TestHistory h = new TestHistory(dir);
        SavedTest t = test(TIME, "", 0.0123456789, null, null, null, Map.of(SOUTH, 0));
        SavedTest later = test(TIME.plusHours(1), "", 0.0123456789, null, null, null, Map.of(SOUTH, 0));
        assertNull(h.justSaved(t));
        TestHistory.Entry e = h.save(t);
        assertEquals(e, h.justSaved(later));
        assertNull(h.justSaved(test(TIME, "", 0.02, null, null, null, Map.of(SOUTH, 0))));
        h.delete(h.of(t).getFirst());
        assertNull(h.justSaved(later), "deleted, so it can be saved again");
    }

    @Test
    void devicesWithoutAUsbIdGoByName() {
        SavedTest a = new SavedTest(TIME, "", "One", "0000:0000", null, null, null, null, null, null, null, null, null, Map.of());
        SavedTest b = new SavedTest(TIME, "", "Two", "0000:0000", null, null, null, null, null, null, null, null, null, Map.of());
        assertFalse(a.sameModel(b));
        assertTrue(a.sameModel(a));
        assertTrue(empty().sameModel(new SavedTest(TIME, "", "Renamed", "045e:028e", null, null, null, null, null, null,
                null, null, null, Map.of())), "mapping a controller can rename it");
    }

    @Test
    void theNoteIsNotReadAsMarkdown() {
        String md = Comparison.of(test(TIME, "a | *b*", 0.1, null, null, null, Map.of()),
                test(TIME, "", 0.1, null, null, null, Map.of()), PAD).markdown();
        assertTrue(md.contains("- Before: 2026-12-27 12:00, a \\| \\*b\\*\n"), md);
        assertTrue(md.contains("| Left stick drift | 10.0% | 10.0% | About the same |\n"), md);
    }
}
