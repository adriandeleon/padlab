package dev.padlab;

import org.junit.jupiter.api.Test;

import static dev.padlab.GamepadState.EAST;
import static dev.padlab.GamepadState.SOUTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ButtonTestTest {

    private static final long MS = 1_000_000L;

    @Test
    void pressTicksOffTheButton() {
        ButtonTest t = new ButtonTest();
        assertFalse(t.tested(SOUTH));
        t.record(SOUTH, true, 100 * MS);
        assertTrue(t.tested(SOUTH));
        assertFalse(t.tested(EAST));
        assertEquals(1, t.presses());
    }

    @Test
    void releaseReportsHowLongItWasHeld() {
        ButtonTest t = new ButtonTest();
        t.record(SOUTH, true, 100 * MS);
        ButtonTest.Entry up = t.record(SOUTH, false, 185 * MS);
        assertEquals(85 * MS, up.held());
        assertEquals(85 * MS, up.time());   // times count from the first event
        assertFalse(up.down());
    }

    @Test
    void pressSoonAfterReleaseIsChatter() {
        ButtonTest t = new ButtonTest();
        t.record(SOUTH, true, 0);
        t.record(SOUTH, false, 80 * MS);
        ButtonTest.Entry bounce = t.record(SOUTH, true, 88 * MS);
        assertTrue(bounce.chatter());
        assertEquals(8 * MS, bounce.gap());
        assertEquals(1, t.chatter(SOUTH));
        assertEquals(1, t.chatterTotal());
        assertEquals(2, t.presses());
    }

    @Test
    void fastHumanTappingIsNotChatter() {
        ButtonTest t = new ButtonTest();
        long time = 0;
        for (int i = 0; i < 10; i++) {          // 10 taps a second: 60 ms down, 40 ms up
            assertFalse(t.record(SOUTH, true, time).chatter());
            t.record(SOUTH, false, time + 60 * MS);
            time += 100 * MS;
        }
        assertEquals(0, t.chatterTotal());
    }

    @Test
    void firstPressIsNeverChatter() {
        assertFalse(new ButtonTest().record(SOUTH, true, 5 * MS).chatter());
    }

    @Test
    void chatterIsPerButton() {
        ButtonTest t = new ButtonTest();
        t.record(SOUTH, true, 0);
        t.record(SOUTH, false, 50 * MS);
        assertFalse(t.record(EAST, true, 52 * MS).chatter());   // a different button right after is fine
    }

    @Test
    void logIsNewestFirstAndCapped() {
        ButtonTest t = new ButtonTest();
        for (int i = 0; i < ButtonTest.MAX_ENTRIES + 10; i++) {
            t.record(SOUTH, i % 2 == 0, i * 100 * MS);
        }
        var entries = t.entries();
        assertEquals(ButtonTest.MAX_ENTRIES, entries.size());
        assertEquals((ButtonTest.MAX_ENTRIES + 9) * 100 * MS, entries.getFirst().time());
    }

    @Test
    void triggersAreTestedHalfwayIn() {
        ButtonTest t = new ButtonTest();
        t.trigger(0, 0.3);
        assertFalse(t.triggerTested(0));
        t.trigger(0, 0.6);
        t.trigger(0, 0.0);
        assertTrue(t.triggerTested(0));
        assertFalse(t.triggerTested(1));
    }

    @Test
    void clearStartsOver() {
        ButtonTest t = new ButtonTest();
        t.record(SOUTH, true, 0);
        t.record(SOUTH, false, 50 * MS);
        t.record(SOUTH, true, 55 * MS);
        t.trigger(1, 1.0);
        t.clear();
        assertFalse(t.tested(SOUTH));
        assertFalse(t.triggerTested(1));
        assertEquals(0, t.presses());
        assertEquals(0, t.chatterTotal());
        assertTrue(t.entries().isEmpty());
        // The old release is forgotten, so this is not chatter, and times start again from 0
        ButtonTest.Entry e = t.record(SOUTH, true, 60 * MS);
        assertFalse(e.chatter());
        assertEquals(0, e.time());
    }
}
