package dev.padlab;

/**
 * Recent values of a controller's six axes, kept as a step function over time: each value
 * holds until the next one. Each axis keeps its newest {@link #CAPACITY} values, about
 * 30 seconds of a 1000 Hz controller moving that axis all the time.
 */
public final class AxisHistory {

    public static final int CAPACITY = 1 << 15;

    private final int mask;
    private final long[][] times = new long[GamepadState.AXIS_COUNT][];
    private final short[][] values = new short[GamepadState.AXIS_COUNT][];
    private final int[] start = new int[GamepadState.AXIS_COUNT];
    private final int[] size = new int[GamepadState.AXIS_COUNT];

    public AxisHistory() {
        this(CAPACITY);
    }

    /** @param capacity values kept per axis; a power of two */
    AxisHistory(int capacity) {
        if (Integer.bitCount(capacity) != 1) throw new IllegalArgumentException("capacity must be a power of two");
        mask = capacity - 1;
        for (int a = 0; a < GamepadState.AXIS_COUNT; a++) {
            times[a] = new long[capacity];
            values[a] = new short[capacity];
        }
    }

    /** Records a new value. Ignored if it is older than the newest value already recorded for that axis. */
    public void add(int axis, long time, short value) {
        if (axis < 0 || axis >= GamepadState.AXIS_COUNT) return;
        int n = size[axis];
        if (n > 0 && time < time(axis, n - 1)) return;
        int slot;
        if (n == times[axis].length) {
            slot = start[axis];
            start[axis] = (start[axis] + 1) & mask;
        } else {
            slot = (start[axis] + n) & mask;
            size[axis] = n + 1;
        }
        times[axis][slot] = time;
        values[axis][slot] = value;
    }

    public boolean isEmpty(int axis) {
        return size[axis] == 0;
    }

    /** An independent copy, for a paused graph. */
    public AxisHistory copy() {
        AxisHistory c = new AxisHistory(mask + 1);
        for (int a = 0; a < GamepadState.AXIS_COUNT; a++) {
            System.arraycopy(times[a], 0, c.times[a], 0, times[a].length);
            System.arraycopy(values[a], 0, c.values[a], 0, values[a].length);
        }
        System.arraycopy(start, 0, c.start, 0, start.length);
        System.arraycopy(size, 0, c.size, 0, size.length);
        return c;
    }

    /**
     * The lowest and highest value of an axis in each of {@code columns} equal slices of
     * {@code [from, to)}, scaled like {@link GamepadState#axis}. A slice where the value
     * didn't change shows the value before it; slices before the first recorded value are NaN.
     * Drawing a vertical line from min to max per slice shows every spike, however short.
     *
     * @return {@code {min, max}}, each {@code columns} long
     */
    public float[][] envelope(int axis, long from, long to, int columns) {
        float[] min = new float[columns], max = new float[columns];
        int n = size[axis];
        int i = firstAtOrAfter(axis, from);
        float carry = i > 0 ? scale(value(axis, i - 1)) : Float.NaN;
        long span = to - from;
        for (int c = 0; c < columns; c++) {
            long end = from + span * (c + 1) / columns;
            float lo = carry, hi = carry;
            while (i < n && time(axis, i) < end) {
                float v = scale(value(axis, i));
                if (Float.isNaN(lo)) {
                    lo = hi = v;
                } else {
                    lo = Math.min(lo, v);
                    hi = Math.max(hi, v);
                }
                carry = v;
                i++;
            }
            min[c] = lo;
            max[c] = hi;
        }
        return new float[][]{min, max};
    }

    /** The axis value at time {@code t} (the last one recorded at or before it), scaled; NaN if none. */
    public float valueAt(int axis, long t) {
        int i = firstAtOrAfter(axis, t);
        if (i < size[axis] && time(axis, i) == t) return scale(value(axis, i));
        return i > 0 ? scale(value(axis, i - 1)) : Float.NaN;
    }

    /** Scales a raw SDL axis value the same way as {@link GamepadState#axis}. */
    static float scale(short v) {
        return v < 0 ? v / 32768f : v / 32767f;
    }

    private long time(int axis, int i) {
        return times[axis][(start[axis] + i) & mask];
    }

    private short value(int axis, int i) {
        return values[axis][(start[axis] + i) & mask];
    }

    /** Index of the first value recorded at or after {@code t}, or the count if there is none. */
    private int firstAtOrAfter(int axis, long t) {
        int lo = 0, hi = size[axis];
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (time(axis, mid) < t) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }
}
