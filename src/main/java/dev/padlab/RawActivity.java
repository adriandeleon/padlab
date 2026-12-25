package dev.padlab;

/**
 * What a device's raw inputs have done since they were last reset: how far each axis went,
 * and which buttons and hat directions were used. Fed from SDL's events, so a press or a
 * spike too short for the screen to show is still counted.
 */
public final class RawActivity {

    private final short[] min, max;
    private final boolean[] pressed;
    private final byte[] directions;

    /** @param axes where each axis is now, which its range starts from */
    public RawActivity(short[] axes, int buttons, int hats) {
        min = axes.clone();
        max = axes.clone();
        pressed = new boolean[buttons];
        directions = new byte[hats];
    }

    public void axis(int axis, short value) {
        if (axis >= min.length) return;
        if (value < min[axis]) min[axis] = value;
        if (value > max[axis]) max[axis] = value;
    }

    public void button(int button) {
        if (button < pressed.length) pressed[button] = true;
    }

    /** @param position SDL_HAT_* bits, 0 when centred */
    public void hat(int hat, byte position) {
        if (hat < directions.length) directions[hat] |= position;
    }

    /** Starts again from where everything is now, so whatever is held down still counts. */
    public void reset(short[] axes, boolean[] buttons, byte[] hats) {
        System.arraycopy(axes, 0, min, 0, min.length);
        System.arraycopy(axes, 0, max, 0, max.length);
        System.arraycopy(buttons, 0, pressed, 0, pressed.length);
        System.arraycopy(hats, 0, directions, 0, directions.length);
    }

    public short[] min() {
        return min.clone();
    }

    public short[] max() {
        return max.clone();
    }

    /** Which buttons have been pressed. */
    public boolean[] pressed() {
        return pressed.clone();
    }

    /** SDL_HAT_* bits each hat has been pushed to. */
    public byte[] directions() {
        return directions.clone();
    }
}
