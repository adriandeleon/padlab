package dev.padlab;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Checks that one trigger's value follows it evenly from rest to a full press and back.
 *
 * <p>PadLab can't see the finger, so one pull can't tell a fault from an uneven pull. That's why it
 * takes {@link #PULLS} slow ones: a value missing from all of them, or a stop at the same place in
 * nearly all of them, comes from the trigger. Only changes far too sudden for a slow pull count when
 * they happen once.
 */
public final class TriggerTest {

    /** Slow pulls needed for a result. */
    public static final int PULLS = 3;
    /** A pull faster than this skips values by itself: controllers report only every few milliseconds. */
    static final long SLOW_NANOS = 1_000_000_000L;
    /** Part of the travel that has to be missing from every pull to count. */
    static final double SKIP = 0.05;
    /** Change between two reports that no slow pull makes. */
    static final double JUMP = 0.08;
    /** The value has to stay within this… */
    static final double FLAT = 0.015;
    /** …for this long, and for this share of the pull, to count as a stop. */
    static final long FLAT_NANOS = 200_000_000L;
    static final double FLAT_SHARE = 0.12;
    /** Stops this close to each other are at the same place. */
    static final double SAME_PLACE = 0.03;
    /** Stops this close to either end are the finger starting or finishing. */
    static final double END = 0.05;

    /** Past the first it's pulled, back below the second it's let go. */
    private static final double PULLED = 0.6, LET_GO = 0.4;
    /** Values this close to the lowest or highest count as being there. */
    private static final double NEAR = 0.02;
    /** Dropping out for less than this is a glitch, not letting go. */
    private static final long GLITCH_NANOS = 50_000_000L;
    /** It has to stay put this long after being let go to have come to rest. */
    private static final long REST_NANOS = 300_000_000L;

    /** Samples from {@code first} (the last at rest) to {@code last} (the first at the end of the press). */
    private record Pull(int first, int last, long nanos) {
        private boolean slow() {
            return nanos >= SLOW_NANOS;
        }
    }

    /**
     * How far along the test is.
     *
     * @param pulls   pulls that count so far
     * @param tooFast the last pull was too fast to count
     * @param done    there are enough pulls, and the trigger has come to rest
     */
    public record Progress(int pulls, boolean tooFast, boolean done) {
    }

    private long[] times = new long[4096];
    private float[] values = new float[4096];
    private int size;

    public void clear() {
        size = 0;
    }

    /** Adds a value, 0..1, with its time in nanoseconds. Ignored if it's older than the last one. */
    public void add(long time, double value) {
        if (size > 0 && time < times[size - 1]) return;
        if (size == times.length) {
            times = Arrays.copyOf(times, size * 2);
            values = Arrays.copyOf(values, size * 2);
        }
        times[size] = time;
        values[size++] = (float) value;
    }

    /** @param now the present, on the clock of the samples: a value holds until the next one */
    public Progress progress(long now) {
        List<Pull> all = pulls(now);
        boolean digital = digital(all);
        int count = digital ? all.size() : (int) all.stream().filter(Pull::slow).count();
        boolean resting = size > 0 && values[size - 1] < LET_GO && now - times[size - 1] >= REST_NANOS;
        return new Progress(count, !digital && !all.isEmpty() && !all.getLast().slow(), count >= PULLS && resting);
    }

    /** The result, or null if there weren't enough slow pulls. */
    public TriggerResult result(long now) {
        List<Pull> all = pulls(now);
        double furthest = 0;
        for (int i = 0; i < size; i++) furthest = Math.max(furthest, values[i]);
        if (all.size() >= PULLS && digital(all)) {
            return new TriggerResult(all.size(), true, furthest, rest(all, now), List.of(), 0, List.of());
        }
        List<Pull> slow = all.stream().filter(Pull::slow).toList();
        if (slow.size() < PULLS) return null;
        List<TriggerResult.Range> skips = skips(slow);
        return new TriggerResult(slow.size(), false, furthest, rest(all, now), skips, jumps(slow, skips), flats(slow));
    }

    private long until(int i, long now) {
        return i + 1 < size ? times[i + 1] : Math.max(now, times[i]);
    }

    private List<Pull> pulls(long now) {
        List<Pull> pulls = new ArrayList<>();
        int i = 0, from = 0;                        // from: where it was last let go
        while (i < size) {
            while (i < size && values[i] < PULLED) i++;
            if (i == size) break;
            int first = leavesRest(from, i, now);
            int end = i;                            // the first sample after it's let go
            while (end < size && !letGo(end, now)) end++;
            float peak = 0;
            for (int k = i; k < end; k++) peak = Math.max(peak, values[k]);
            int last = i;
            while (values[last] < peak - NEAR) last++;
            // From the first value off its rest: the sample before it can be from long ago
            pulls.add(new Pull(first, last, times[last] - times[Math.min(first + 1, last)]));
            i = from = end;
        }
        return pulls;
    }

    /** Whether it drops at sample i and stays down. */
    private boolean letGo(int i, long now) {
        if (values[i] >= LET_GO) return false;
        for (int k = i; k < size && times[k] - times[i] < GLITCH_NANOS; k++) {
            if (values[k] >= LET_GO) return false;
        }
        return Math.max(now, times[size - 1]) - times[i] >= GLITCH_NANOS;
    }

    /** The last sample at rest between {@code from} and the pull at {@code to}. */
    private int leavesRest(int from, int to, long now) {
        float min = 1;
        for (int k = from; k < to; k++) min = Math.min(min, values[k]);
        int near = from;
        for (int k = to - 1; k >= from; k--) {
            if (values[k] > min + NEAR) continue;
            if (until(k, now) - times[k] >= GLITCH_NANOS) return k;
            if (near == from) near = k;             // in case it never holds still
        }
        return near;
    }

    /** Whether no pull ever reported anything between the two ends. */
    private boolean digital(List<Pull> pulls) {
        for (Pull p : pulls) {
            for (int k = p.first; k <= p.last; k++) {
                if (values[k] > NEAR && values[k] < 1 - NEAR) return false;
            }
        }
        return !pulls.isEmpty();
    }

    private List<TriggerResult.Range> skips(List<Pull> pulls) {
        int n = 0;
        for (Pull p : pulls) n += p.last - p.first + 1;
        float[] seen = new float[n];
        n = 0;
        for (Pull p : pulls) {
            for (int k = p.first; k <= p.last; k++) seen[n++] = values[k];
        }
        Arrays.sort(seen);
        List<TriggerResult.Range> skips = new ArrayList<>();
        for (int k = 1; k < n; k++) {
            if (seen[k] - seen[k - 1] >= SKIP) skips.add(new TriggerResult.Range(seen[k - 1], seen[k]));
        }
        return skips;
    }

    private int jumps(List<Pull> pulls, List<TriggerResult.Range> skips) {
        int jumps = 0;
        for (Pull p : pulls) {
            long dropped = Long.MIN_VALUE / 2;
            for (int k = p.first + 1; k <= p.last; k++) {
                float a = values[k - 1], b = values[k];
                if (Math.abs(b - a) < JUMP) continue;
                if (b < a) {
                    // Falling back below a skipped part is the same fault
                    if (skips.stream().noneMatch(s -> b <= s.from() && a >= s.to())) jumps++;
                    dropped = times[k];
                } else if (times[k] - dropped >= GLITCH_NANOS      // coming back up after a drop is the same jump
                        && skips.stream().noneMatch(s -> a <= s.from() && b >= s.to())) {
                    jumps++;
                }
            }
        }
        return jumps;
    }

    private List<Double> flats(List<Pull> pulls) {
        List<List<Double>> stops = pulls.stream().map(this::stops).toList();
        int needed = (int) Math.ceil(pulls.size() * 0.75);
        List<Double> flats = new ArrayList<>();
        for (List<Double> pull : stops) {
            for (double at : pull) {
                long same = stops.stream().filter(o -> o.stream().anyMatch(x -> Math.abs(x - at) <= SAME_PLACE)).count();
                if (same >= needed && flats.stream().noneMatch(x -> Math.abs(x - at) <= 2 * SAME_PLACE)) flats.add(at);
            }
        }
        flats.sort(null);
        return flats;
    }

    /** Where the value stood still during a pull. */
    private List<Double> stops(Pull p) {
        List<Double> stops = new ArrayList<>();
        double needed = Math.max(FLAT_NANOS, p.nanos * FLAT_SHARE);
        int i = p.first + 1;
        while (i < p.last) {
            float lo = values[i], hi = values[i];
            int k = i + 1;
            while (k <= p.last && Math.max(hi, values[k]) - Math.min(lo, values[k]) <= FLAT) {
                lo = Math.min(lo, values[k]);
                hi = Math.max(hi, values[k]);
                k++;
            }
            double at = (lo + hi) / 2;
            boolean still = k <= p.last && times[k] - times[i] >= needed;
            if (still && at > END && at < values[p.last] - END) {
                stops.add(at);
                i = k;
            } else {
                i++;
            }
        }
        return stops;
    }

    /** The furthest from 0 that it came to rest after a pull, even if it went back later. */
    private double rest(List<Pull> pulls, long now) {
        double rest = 0;
        for (int n = 0; n < pulls.size(); n++) {
            int to = n + 1 < pulls.size() ? pulls.get(n + 1).first : size - 1;
            for (int i = pulls.get(n).last; i <= to; i++) {
                float lo = values[i], hi = values[i];
                if (lo >= LET_GO) continue;
                int k = i;
                while (k < to && Math.max(hi, values[k + 1]) - Math.min(lo, values[k + 1]) <= NEAR / 2) {
                    k++;
                    lo = Math.min(lo, values[k]);
                    hi = Math.max(hi, values[k]);
                }
                if (until(k, now) - times[i] >= REST_NANOS) {
                    rest = Math.max(rest, lo);
                    i = k;
                }
            }
        }
        return rest;
    }
}
