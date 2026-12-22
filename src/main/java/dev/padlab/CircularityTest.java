package dev.padlab;

import java.util.Arrays;

/**
 * Records how far one stick reaches in each direction while it is rotated around its
 * outer edge, and compares that outline with a perfect circle of radius 1.
 *
 * <p>The circle is split into {@link #DIRECTIONS} equal slices; each keeps the furthest
 * reach seen in it. Samples close to the centre are ignored, so the stick can pass
 * through the middle without spoiling the result.
 */
public final class CircularityTest {

    /** Number of direction slices (5 degrees each). */
    public static final int DIRECTIONS = 72;

    /** Below this reach in some direction, the stick falls short of full travel there. */
    public static final double SHORT_REACH = 0.97;

    /** Samples nearer the centre than this are not the stick's outer edge. */
    static final double MIN_RADIUS = 0.5;

    private final double[] reach = new double[DIRECTIONS];   // 0 = no sample yet

    /** Adds one stick position, with x and y in -1..1 (y down, as SDL reports it). */
    public void add(double x, double y) {
        double r = Math.hypot(x, y);
        if (r < MIN_RADIUS) return;
        int slice = slice(x, y);
        if (r > reach[slice]) reach[slice] = r;
    }

    public void clear() {
        Arrays.fill(reach, 0);
    }

    /** Furthest reach in each direction slice, 0 where nothing was recorded. Slice 0 starts at +x and slices go clockwise on screen. */
    public double[] reach() {
        return reach.clone();
    }

    /** Fraction of direction slices with a sample, 0..1. */
    public double coverage() {
        int covered = 0;
        for (double r : reach) if (r > 0) covered++;
        return covered / (double) DIRECTIONS;
    }

    /** Mean of |reach − 1| over the covered slices, as a fraction. 0 is a perfect circle. */
    public double averageError() {
        double sum = 0;
        int n = 0;
        for (double r : reach) {
            if (r > 0) {
                sum += Math.abs(r - 1);
                n++;
            }
        }
        return n == 0 ? 0 : sum / n;
    }

    /** Shortest reach among the covered slices, or 0 if none. */
    public double minReach() {
        double min = Double.MAX_VALUE;
        for (double r : reach) if (r > 0) min = Math.min(min, r);
        return min == Double.MAX_VALUE ? 0 : min;
    }

    /** Longest reach among the covered slices, or 0 if none. */
    public double maxReach() {
        double max = 0;
        for (double r : reach) max = Math.max(max, r);
        return max;
    }

    /** Centre angle of a slice, in radians (screen coordinates, y down). */
    public static double angle(int slice) {
        return (slice + 0.5) * 2 * Math.PI / DIRECTIONS;
    }

    static int slice(double x, double y) {
        double a = Math.atan2(y, x);
        if (a < 0) a += 2 * Math.PI;
        return Math.min(DIRECTIONS - 1, (int) (a / (2 * Math.PI) * DIRECTIONS));
    }
}
