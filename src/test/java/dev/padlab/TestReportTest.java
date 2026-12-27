package dev.padlab;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import static dev.padlab.GamepadState.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestReportTest {

    private static final long MS = 1_000_000L;
    private static final LocalDateTime TIME = LocalDateTime.of(2026, 12, 21, 21, 30);

    /** An Xbox pad with only A, B and the two triggers. */
    private static GamepadState pad(String name) {
        boolean[] present = new boolean[BUTTON_COUNT];
        present[SOUTH] = present[EAST] = true;
        return new GamepadState(1, name, "xbox360", 0x045e, 0x028e, new short[AXIS_COUNT], new boolean[BUTTON_COUNT],
                present, true, 2, -1, null, 0, new GamepadState.Finger[0]);
    }

    private static CircularityTest circle(double radius) {
        CircularityTest c = new CircularityTest();
        for (int i = 0; i < CircularityTest.DIRECTIONS; i++) {
            double a = CircularityTest.angle(i);
            c.add(radius * Math.cos(a), radius * Math.sin(a));
        }
        return c;
    }

    private static final TriggerResult SMOOTH = new TriggerResult(3, false, 1, 0, List.of(), 0, List.of());

    /** Both triggers passed their test if they were pressed. */
    private static TestReport report(DriftResult drift, CircularityTest l, CircularityTest r, PollingRate rate,
                                     ButtonTest b, double peakL, double peakR) {
        TriggerResult travel = peakL > 0 ? SMOOTH : null;
        return new TestReport(pad("Test Pad"), TIME, "1.0", "3.4.22", "Linux", drift, l, r, rate, b, peakL, peakR, travel, travel);
    }

    private static ButtonTest allPressed() {
        ButtonTest b = new ButtonTest();
        b.record(SOUTH, true, 0);
        b.record(SOUTH, false, 80 * MS);
        b.record(EAST, true, 200 * MS);
        b.record(EAST, false, 280 * MS);
        b.trigger(0, 1);
        b.trigger(1, 1);
        return b;
    }

    @Test
    void nothingTestedNeverLooksLikeAPass() {
        String m = report(null, new CircularityTest(), new CircularityTest(), null, new ButtonTest(), 0, 0).markdown();
        assertTrue(m.contains("- No tests were run."), m);
        assertTrue(m.contains("- Not tested: buttons, stick drift, stick circularity, polling rate, trigger travel."), m);
        assertFalse(m.contains("No problems found"), m);
        assertFalse(m.contains("works"), m);
    }

    @Test
    void healthyControllerHasNoFindings() {
        String m = report(new DriftResult(0.01, 0.02, 0.08), circle(1), circle(1),
                new PollingRate(1000, 4, 4, 3.9, 4.1, 0.05), allPressed(), 1, 1).markdown();
        assertTrue(m.contains("- No problems found in the tests that were run."), m);
        assertFalse(m.contains("Not tested"), m);
        assertTrue(m.contains("4 of 4 buttons and triggers responded, 2 button presses in total."), m);
        assertTrue(m.contains("No drift."), m);
        assertTrue(m.contains("250 Hz: a report every 4.00 ms (range 3.90–4.10 ms, jitter 0.05 ms, 1000 reports)."), m);
        assertTrue(m.contains("Tested on 2026-12-21 21:30 with PadLab 1.0, SDL 3.4.22, Linux."), m);
    }

    @Test
    void problemsAreInTheSummary() {
        ButtonTest b = allPressed();
        b.record(SOUTH, true, 500 * MS);
        b.record(SOUTH, false, 580 * MS);
        b.record(SOUTH, true, 586 * MS);
        String m = report(new DriftResult(0.20, 0.01, 0.08), circle(1), circle(0.9), null, b, 1, 0.8).markdown();
        assertTrue(m.contains("- **A chatters**: 1 press registered within 20 ms of a release"), m);
        assertTrue(m.contains("- **Stick drift**: left 20.0%, right 1.0% at rest, beyond the 8% dead zone."), m);
        assertTrue(m.contains("- **Right stick falls short**: it reaches only 90.0%"), m);
        assertFalse(m.contains("Left stick falls short"), m);
        assertTrue(m.contains("- **RT peaked at 80.0%**"), m);
        assertTrue(m.contains("- Not tested: polling rate."), m);
        assertTrue(m.contains("| A | chatters (×1) |"), m);
        assertTrue(m.contains("| B | works |"), m);
    }

    @Test
    void partlyTestedControlsAreCounted() {
        ButtonTest b = new ButtonTest();
        b.record(SOUTH, true, 0);
        String m = report(null, circle(1), new CircularityTest(), null, b, 0, 0).markdown();
        assertFalse(m.contains("No tests were run"), m);
        assertTrue(m.contains("1 of 4 buttons and triggers responded, 1 button press in total."), m);
        assertTrue(m.contains("Not tested: 3 buttons or triggers, stick drift, right stick circularity, polling rate, trigger travel."), m);
        assertTrue(m.contains("| B | not pressed |"), m);
        assertTrue(m.contains("| Right | not tested |"), m);
    }

    @Test
    void slowPullsAreReported() {
        TriggerResult worn = new TriggerResult(3, false, 1, 0.05, List.of(new TriggerResult.Range(0.3, 0.45)), 0, List.of());
        TestReport r = new TestReport(pad("Test Pad"), TIME, "1.0", "3.4.22", "Linux", null, circle(1), circle(1), null,
                new ButtonTest(), 1, 1, worn, new TriggerResult(3, true, 1, 0, List.of(), 0, List.of()));
        String m = r.markdown();
        assertTrue(m.contains("- **LT** skips from 30% to 45% in every pull.\n- **LT** rested at 5% after being let go.\n"), m);
        assertTrue(m.contains("| LT | 100.0% | not smooth, see the summary | 5.0% |"), m);
        assertTrue(m.contains("| RT | 100.0% | only 0% or 100%, like a button | 0.0% |"), m);
        m = new TestReport(pad("Test Pad"), TIME, "1.0", "3.4.22", "Linux", null, circle(1), circle(1), null,
                new ButtonTest(), 1, 1, SMOOTH, null).markdown();
        assertTrue(m.contains("polling rate, RT travel."), m);
        assertTrue(m.contains("| RT | 100.0% | not tested |  |"), m);
    }

    @Test
    void numbersDoNotDependOnTheSystemLanguage() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            String m = report(new DriftResult(0.012, 0, 0.08), circle(1), circle(1), null, new ButtonTest(), 0, 0).markdown();
            assertTrue(m.contains("| Left | 1.2% |"), m);
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void deviceNameCannotBreakTheMarkdownOrTheFileName() {
        TestReport r = new TestReport(pad("Pad | *X*\n../v2"), TIME, "1.0", "3.4.22", "Linux", null,
                new CircularityTest(), new CircularityTest(), null, new ButtonTest(), 0, 0, null, null);
        assertTrue(r.markdown().contains("| Name | Pad \\| \\*X\\* ../v2 |"), r.markdown());
        assertEquals("padlab-pad-x-v2-2026-12-21-2130.md", r.fileName());
    }

    @Test
    void deadZonesAreSuggestedPerStick() {
        String m = report(new DriftResult(0.04, 0.01, 0.08), circle(1), circle(1), null, allPressed(), 1, 1).markdown();
        assertTrue(m.contains("| Left | 4.0% | 7% |"), m);
        assertTrue(m.contains("| Right | 1.0% | 5% |"), m);
        assertTrue(m.contains("- No problems found in the tests that were run."), m);
    }

    @Test
    void aStickTooFarOffIsAProblemWhateverTheDeadZone() {
        String m = report(new DriftResult(1, 0.01, 0.08), circle(1), circle(1), null, allPressed(), 1, 1).markdown();
        assertTrue(m.contains("| Left | 100.0% | none, too far off centre |"), m);
        assertTrue(m.contains("- **Stick drift**: left 100.0%, right 1.0% at rest, beyond the 8% dead zone. "
                + "The left stick is too far off centre for a dead zone to fix."), m);
        m = report(new DriftResult(0.25, 0.26, 0.30), circle(1), circle(1), null, allPressed(), 1, 1).markdown();
        assertTrue(m.contains("- **Stick drift**: left 25.0%, right 26.0% at rest, hidden by the 30% dead zone. "
                + "Both sticks are too far off centre for a dead zone to fix."), m);
    }
}
