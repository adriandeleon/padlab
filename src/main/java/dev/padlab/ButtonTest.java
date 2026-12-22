package dev.padlab;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

import static dev.padlab.GamepadState.*;

/**
 * Button checklist and press log for one controller.
 *
 * <p>Each button is ticked off once it has been pressed. A press that starts less than
 * {@link #CHATTER_NANOS} after the same button was released is marked as chatter: nobody
 * taps that fast, so it is almost always a worn switch registering one press as several.
 */
public final class ButtonTest {

    /** Shortest release-to-press gap that still counts as a separate press. */
    public static final long CHATTER_NANOS = 20_000_000L;
    /** A trigger counts as tested once it is pressed this far. */
    public static final double TRIGGER_TESTED = 0.5;
    /** Log entries kept; older ones are dropped. */
    public static final int MAX_ENTRIES = 500;

    /** The left and right trigger in {@link #ORDER}; every other entry is an SDL_GamepadButton. */
    public static final int LT = -1, RT = -2;
    /** Order in which buttons and triggers are listed. */
    static final int[] ORDER = {SOUTH, EAST, WEST, NORTH, DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT,
            LEFT_SHOULDER, RIGHT_SHOULDER, LT, RT, LEFT_STICK, RIGHT_STICK, BACK, GUIDE, START, MISC1, TOUCHPAD,
            LEFT_PADDLE1, LEFT_PADDLE2, RIGHT_PADDLE1, RIGHT_PADDLE2, 21, 22, 23, 24, 25};

    private static final long NONE = Long.MIN_VALUE;

    /**
     * One press or release.
     *
     * @param time    nanoseconds since the first event recorded
     * @param held    for a release, how long the button was held in nanoseconds; -1 for a press or if unknown
     * @param gap     for a press, nanoseconds since the button was last released; -1 for a release or a first press
     * @param chatter for a press, whether it came too soon after the last release to be a real press
     */
    public record Entry(long time, int button, boolean down, long held, long gap, boolean chatter) {
    }

    private final boolean[] tested = new boolean[GamepadState.BUTTON_COUNT];
    private final int[] chatters = new int[GamepadState.BUTTON_COUNT];
    private final long[] downAt = new long[GamepadState.BUTTON_COUNT];
    private final long[] upAt = new long[GamepadState.BUTTON_COUNT];
    private final boolean[] triggerTested = new boolean[2];
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private long origin;
    private int presses, chatterTotal;

    public ButtonTest() {
        clear();
    }

    public void clear() {
        Arrays.fill(tested, false);
        Arrays.fill(chatters, 0);
        Arrays.fill(downAt, NONE);
        Arrays.fill(upAt, NONE);
        Arrays.fill(triggerTested, false);
        entries.clear();
        origin = NONE;
        presses = chatterTotal = 0;
    }

    /** Records a press or release; {@code timestamp} is in nanoseconds on any steady clock. */
    public Entry record(int button, boolean down, long timestamp) {
        if (button < 0 || button >= tested.length) return null;
        if (origin == NONE) origin = timestamp;
        Entry entry;
        if (down) {
            long gap = upAt[button] == NONE ? -1 : timestamp - upAt[button];
            boolean chatter = gap >= 0 && gap < CHATTER_NANOS;
            tested[button] = true;
            presses++;
            if (chatter) {
                chatters[button]++;
                chatterTotal++;
            }
            downAt[button] = timestamp;
            entry = new Entry(timestamp - origin, button, true, -1, gap, chatter);
        } else {
            long held = downAt[button] == NONE ? -1 : timestamp - downAt[button];
            downAt[button] = NONE;
            upAt[button] = timestamp;
            entry = new Entry(timestamp - origin, button, false, held, -1, false);
        }
        entries.addFirst(entry);
        if (entries.size() > MAX_ENTRIES) entries.removeLast();
        return entry;
    }

    /** Ticks off a trigger (0 left, 1 right) once it is pressed far enough. */
    public void trigger(int side, double value) {
        if (value >= TRIGGER_TESTED) triggerTested[side] = true;
    }

    public boolean tested(int button) {
        return tested[button];
    }

    public boolean triggerTested(int side) {
        return triggerTested[side];
    }

    /** Presses of this button that were chatter. */
    public int chatter(int button) {
        return chatters[button];
    }

    public int presses() {
        return presses;
    }

    public int chatterTotal() {
        return chatterTotal;
    }

    /** The log, newest first. */
    public List<Entry> entries() {
        return List.copyOf(entries);
    }
}
