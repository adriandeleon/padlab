package dev.padlab;

import java.util.Arrays;

/**
 * How often a controller sent input reports during a measurement, worked out from the
 * timestamps SDL gives each input event. Events from one report share a timestamp, so
 * each distinct timestamp counts as one report. Reports only produce events when
 * something changed, which is why the sticks must keep moving during the measurement.
 *
 * @param reports    distinct report timestamps seen
 * @param medianMs   median time between reports
 * @param meanMs     mean time between reports
 * @param minMs      shortest time between reports
 * @param maxMs      longest time between reports
 * @param jitterMs   standard deviation of the time between reports
 */
public record PollingRate(int reports, double medianMs, double meanMs, double minMs, double maxMs, double jitterMs) {

    /** Gaps longer than this are pauses in the input (stick held still), not report intervals. */
    static final long MAX_INTERVAL_NANOS = 50_000_000L;

    /** Fewer intervals than this is not enough to say anything. */
    static final int MIN_INTERVALS = 20;

    /** Reports per second, from the median interval. */
    public double hz() {
        return 1000.0 / medianMs;
    }

    /** True if enough input arrived to trust the numbers. */
    public boolean usable() {
        return medianMs > 0;
    }

    /**
     * @param timestamps distinct report timestamps in nanoseconds, in arrival order
     * @param count      how many entries of {@code timestamps} are filled
     */
    public static PollingRate from(long[] timestamps, int count) {
        long[] intervals = new long[Math.max(0, count - 1)];
        int n = 0;
        for (int i = 1; i < count; i++) {
            long d = timestamps[i] - timestamps[i - 1];
            if (d > 0 && d <= MAX_INTERVAL_NANOS) {
                intervals[n++] = d;
            }
        }
        if (n < MIN_INTERVALS) {
            return new PollingRate(count, 0, 0, 0, 0, 0);
        }
        long[] sorted = Arrays.copyOf(intervals, n);
        Arrays.sort(sorted);
        double median = n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0;
        double mean = 0;
        for (int i = 0; i < n; i++) mean += sorted[i];
        mean /= n;
        double variance = 0;
        for (int i = 0; i < n; i++) variance += (sorted[i] - mean) * (sorted[i] - mean);
        variance /= n;
        return new PollingRate(count, median / 1e6, mean / 1e6, sorted[0] / 1e6, sorted[n - 1] / 1e6,
                Math.sqrt(variance) / 1e6);
    }
}
