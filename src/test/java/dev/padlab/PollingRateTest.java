package dev.padlab;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PollingRateTest {

    private static long[] steady(int count, long periodNanos) {
        long[] ts = new long[count];
        for (int i = 0; i < count; i++) ts[i] = 1_000_000_000L + i * periodNanos;
        return ts;
    }

    @Test
    void steady250Hz() {
        long[] ts = steady(1000, 4_000_000);
        PollingRate r = PollingRate.from(ts, ts.length);
        assertTrue(r.usable());
        assertEquals(250, r.hz(), 1e-9);
        assertEquals(4.0, r.medianMs(), 1e-9);
        assertEquals(0.0, r.jitterMs(), 1e-9);
        assertEquals(1000, r.reports());
    }

    @Test
    void steady1000Hz() {
        long[] ts = steady(4000, 1_000_000);
        assertEquals(1000, PollingRate.from(ts, ts.length).hz(), 1e-9);
    }

    @Test
    void pausesInTheInputAreLeftOut() {
        long[] ts = steady(500, 8_000_000);                 // 125 Hz
        for (int i = 250; i < ts.length; i++) ts[i] += 2_000_000_000L;   // a 2 s pause halfway
        PollingRate r = PollingRate.from(ts, ts.length);
        assertEquals(125, r.hz(), 1e-9);
        assertEquals(8.0, r.maxMs(), 1e-9);
    }

    @Test
    void jitterIsTheSpreadOfTheIntervals() {
        long[] ts = new long[1001];
        long t = 0;
        for (int i = 0; i < ts.length; i++) {
            ts[i] = t;
            t += i % 2 == 0 ? 3_000_000 : 5_000_000;   // alternating 3 ms and 5 ms
        }
        PollingRate r = PollingRate.from(ts, ts.length);
        assertEquals(4.0, r.meanMs(), 1e-9);
        assertEquals(1.0, r.jitterMs(), 1e-9);
        assertEquals(3.0, r.minMs(), 1e-9);
        assertEquals(5.0, r.maxMs(), 1e-9);
    }

    @Test
    void tooLittleInputIsNotUsable() {
        long[] ts = steady(10, 4_000_000);
        assertFalse(PollingRate.from(ts, ts.length).usable());
        assertFalse(PollingRate.from(new long[0], 0).usable());
    }

    @Test
    void onlyTheFilledPartOfTheArrayCounts() {
        long[] ts = new long[1 << 16];
        System.arraycopy(steady(500, 2_000_000), 0, ts, 0, 500);
        assertEquals(500, PollingRate.from(ts, 500).hz(), 1e-9);
    }
}
