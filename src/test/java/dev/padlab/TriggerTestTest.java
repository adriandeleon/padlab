package dev.padlab;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TriggerTestTest {

    private static final long MS = 1_000_000L;

    /** A trigger that's pulled and let go, reporting changes only, in steps of 1/255, like a real one. */
    private static final class Rig {
        final TriggerTest test = new TriggerTest();
        final Random random = new Random(7);
        final DoubleUnaryOperator fault;
        long now, period = 8 * MS;
        double last = -1, rest;

        Rig(DoubleUnaryOperator fault) {
            this.fault = fault;
            hold(0, 500);
        }

        void report(double position) {
            double v = Math.round(Math.clamp(fault.applyAsDouble(position), 0, 1) * 255) / 255.0;
            if (v != last) test.add(now, v);
            last = v;
            now += period;
        }

        void hold(double position, int ms) {
            for (long end = now + ms * MS; now < end; ) report(position);
        }

        /** Slow at both ends and unsteady, like a finger. */
        Rig pull(int ms) {
            long start = now;
            double wobble = 0.01 + 0.01 * random.nextDouble(), phase = random.nextDouble() * 6;
            while (now - start < ms * MS) {
                double t = (now - start) / (double) (ms * MS);
                double ease = t * t * (3 - 2 * t);
                report(Math.clamp(ease + wobble * Math.sin(phase + t * 20) * Math.sin(Math.PI * t), 0, 1));
            }
            hold(1, 200);
            for (double p = 0.8; p > rest; p -= 0.25) report(p);
            hold(rest, 500);
            return this;
        }

        Rig pulls(int n, int ms) {
            for (int i = 0; i < n; i++) pull(ms + i * 130);
            return this;
        }

        TriggerResult result() {
            TriggerResult r = test.result(now);
            assertNotNull(r);
            return r;
        }
    }

    @Test
    void aGoodTriggerHasNoProblems() {
        for (int ms : new int[]{1200, 2000, 5000}) {
            for (long period : new long[]{1, 4, 8, 16}) {
                Rig rig = new Rig(p -> p);
                rig.period = period * MS;
                TriggerResult r = rig.pulls(3, ms).result();
                assertEquals(List.of(), r.problems(), ms + " ms pulls, a report every " + period + " ms");
                assertTrue(r.smooth() && r.returns() && r.full() && !r.digital());
                assertEquals(3, r.pulls());
                assertTrue(rig.test.progress(rig.now).done());
            }
        }
    }

    @Test
    void findsAPartItNeverReports() {
        TriggerResult r = new Rig(p -> p > 0.3 && p < 0.45 ? 0.3 : p).pulls(3, 2000).result();
        assertEquals(1, r.skips().size());
        assertEquals(0.30, r.skips().getFirst().from(), 0.02);
        assertEquals(0.45, r.skips().getFirst().to(), 0.03);
        assertEquals(0, r.jumps(), "the same fault isn't counted twice");
        assertFalse(r.smooth());
        assertTrue(r.problems().getFirst().startsWith("skips from 30% to 4"), r.problems().toString());
    }

    @Test
    void findsAJumpThatHappensOnce() {
        boolean[] drop = {false};
        Rig rig = new Rig(p -> drop[0] && p > 0.70 && p < 0.72 ? 0 : p);
        rig.pull(2000);
        drop[0] = true;
        rig.pull(2000);
        drop[0] = false;
        TriggerResult r = rig.pull(2000).result();
        assertEquals(1, r.jumps(), r.toString());
        assertEquals(3, r.pulls(), "dropping out for a moment isn't letting go");
        assertEquals(List.of("jumped once during 3 slow pulls"), r.problems());
    }

    @Test
    void aStopCountsOnlyAtTheSamePlaceEveryTime() {
        TriggerResult r = new Rig(p -> p < 0.4 ? p : p < 0.6 ? 0.4 + (p - 0.4) * 0.05 : 0.41 + (p - 0.6) * 0.59 / 0.4)
                .pulls(3, 2500).result();
        assertEquals(1, r.flats().size(), r.toString());
        assertEquals(0.405, r.flats().getFirst(), 0.02);

        // The finger pausing, somewhere else each time
        double[] stop = {0};
        Rig finger = new Rig(p -> p < stop[0] ? p : p < stop[0] + 0.2 ? stop[0] : stop[0] + (p - stop[0] - 0.2) * (1 - stop[0]) / (0.8 - stop[0]));
        for (double at : new double[]{0.2, 0.4, 0.6}) {
            stop[0] = at;
            finger.pull(2500);
        }
        assertEquals(List.of(), finger.result().problems());
    }

    @Test
    void findsATriggerThatDoesNotReturn() {
        Rig rig = new Rig(p -> p);
        rig.pull(2000);
        rig.rest = 0.06;
        rig.pull(2000);
        rig.rest = 0;
        TriggerResult r = rig.pull(2000).result();
        assertEquals(0.06, r.rest(), 0.005);
        assertEquals(List.of("rested at 6% after being let go"), r.problems());
        assertTrue(r.smooth());
    }

    @Test
    void fastPullsDoNotCount() {
        Rig rig = new Rig(p -> p);
        rig.pulls(5, 150);
        assertEquals(new TriggerTest.Progress(0, true, false), rig.test.progress(rig.now));
        assertNull(rig.test.result(rig.now));
        rig.pulls(2, 2000);
        assertEquals(new TriggerTest.Progress(2, false, false), rig.test.progress(rig.now));
        assertNull(rig.test.result(rig.now));
        assertEquals(List.of(), rig.pull(2000).result().problems());
    }

    @Test
    void aDigitalTriggerIsNotAFault() {
        Rig rig = new Rig(p -> p > 0.5 ? 1 : 0);
        TriggerResult r = rig.pulls(3, 300).result();
        assertTrue(r.digital());
        assertTrue(r.smooth());
        assertEquals(List.of(), r.problems());
        assertTrue(rig.test.progress(rig.now).done());
    }

    @Test
    void notDoneWhileStillPressed() {
        Rig rig = new Rig(p -> p);
        rig.pulls(2, 2000);
        for (double p = 0; p <= 1; p += 0.004) rig.report(p);
        rig.hold(1, 1000);
        assertEquals(new TriggerTest.Progress(3, false, false), rig.test.progress(rig.now));
        assertEquals(new TriggerTest.Progress(0, false, false), new TriggerTest().progress(5));
        assertNull(new TriggerTest().result(5));
    }

    @Test
    void shortTravelIsKept() {
        TriggerResult r = new Rig(p -> p * 0.9).pulls(3, 2000).result();
        assertEquals(0.9, r.furthest(), 0.005);
        assertFalse(r.full());
        assertTrue(r.smooth());
    }
}
