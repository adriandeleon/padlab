package dev.padlab;

/**
 * Immutable snapshot of a device's raw inputs, before any gamepad mapping: axes, buttons and
 * hats by number, as the device reports them. Every device SDL sees has one, gamepads too.
 *
 * @param gamepad    whether it's also usable as a gamepad, and so has a {@link GamepadState}
 * @param type       SDL_JoystickType
 * @param axes       current values, -32768..32767
 * @param axisMin    lowest value of each axis since the last reset
 * @param axisMax    the highest
 * @param buttons    pressed state
 * @param pressed    which buttons have been pressed since the last reset
 * @param hats       current position of each hat, as {@link #UP} .. {@link #LEFT} bits
 * @param directions the directions each hat has been pushed to since the last reset
 * @param key        which gamepad mappings are for it
 * @param mapped     whether PadLab has a mapping of its own saved for it
 */
public record JoystickState(int id, boolean gamepad, String name, int type, int vendor, int product,
                            short[] axes, short[] axisMin, short[] axisMax,
                            boolean[] buttons, boolean[] pressed, byte[] hats, byte[] directions,
                            MappingKey key, boolean mapped) {

    /** SDL_HAT_* bits; a diagonal is two of them. */
    public static final int UP = 1, RIGHT = 2, DOWN = 4, LEFT = 8;

    /** An axis value scaled to -1..1. */
    public static double scaled(short v) {
        return v < 0 ? v / 32768.0 : v / 32767.0;
    }

    /** Whether the axis has moved since the last reset. */
    public boolean moved(int axis) {
        return axisMin[axis] != axisMax[axis];
    }

    public String typeName() {
        return switch (type) {
            case 1 -> "gamepad";
            case 2 -> "wheel";
            case 3 -> "arcade stick";
            case 4 -> "flight stick";
            case 5 -> "dance pad";
            case 6 -> "guitar";
            case 7 -> "drum kit";
            case 8 -> "arcade pad";
            case 9 -> "throttle";
            default -> "joystick";
        };
    }

    public String vidPid() {
        return String.format("%04x:%04x", vendor, product);
    }

    /** Such as "4 axes, 12 buttons, 1 hat". */
    public String inputs() {
        return count(axes.length, "axis", "axes") + ", " + count(buttons.length, "button", "buttons") + ", "
                + count(hats.length, "hat", "hats");
    }

    private static String count(int n, String one, String many) {
        return n == 0 ? "no " + many : n + " " + (n == 1 ? one : many);
    }
}
