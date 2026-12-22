package dev.padlab;

/**
 * Immutable snapshot of one controller, produced by the poller thread and read by the UI.
 *
 * @param axes    raw SDL axis values, indexed by {@link #LEFT_X} .. {@link #RIGHT_TRIGGER}
 * @param buttons pressed state, indexed by SDL_GamepadButton
 * @param present which buttons the controller has, indexed by SDL_GamepadButton
 * @param triggers whether the controller has both analog triggers
 * @param power   SDL_PowerState (-1 error, 0 unknown, 1 on battery, 2 wired/no battery, 3 charging, 4 charged)
 * @param battery battery percent, or -1 if unknown
 */
public record GamepadState(int id, String name, String type, int vendor, int product,
                           short[] axes, boolean[] buttons, boolean[] present, boolean triggers, int power, int battery,
                           Motion motion, int touchpads, Finger[] fingers) {

    /**
     * Motion sensor readings, present only if the controller has an accelerometer or gyroscope.
     *
     * @param accel       latest acceleration in m/s² (x right, y up, z towards the player), gravity included
     * @param gyro        latest rotation rates in rad/s (pitch, yaw, roll), counter-clockwise positive
     * @param accelRate   accelerometer reports per second, 0 if unknown
     * @param gyroRate    gyroscope reports per second, 0 if unknown
     * @param quaternion  estimated orientation {w, x, y, z}, body to world
     */
    public record Motion(boolean hasAccel, boolean hasGyro, float accelRate, float gyroRate,
                         double[] accel, double[] gyro, double[] quaternion,
                         double pitch, double roll, double yaw) {
    }

    /** One touchpad finger: position 0..1 from the top-left corner, pressure 0..1. */
    public record Finger(boolean down, float x, float y, float pressure) {
    }

    // SDL_GamepadAxis
    public static final int LEFT_X = 0, LEFT_Y = 1, RIGHT_X = 2, RIGHT_Y = 3, LEFT_TRIGGER = 4, RIGHT_TRIGGER = 5;
    public static final int AXIS_COUNT = 6;

    // SDL_GamepadButton
    public static final int SOUTH = 0, EAST = 1, WEST = 2, NORTH = 3, BACK = 4, GUIDE = 5, START = 6,
            LEFT_STICK = 7, RIGHT_STICK = 8, LEFT_SHOULDER = 9, RIGHT_SHOULDER = 10,
            DPAD_UP = 11, DPAD_DOWN = 12, DPAD_LEFT = 13, DPAD_RIGHT = 14, MISC1 = 15,
            RIGHT_PADDLE1 = 16, LEFT_PADDLE1 = 17, RIGHT_PADDLE2 = 18, LEFT_PADDLE2 = 19, TOUCHPAD = 20;
    public static final int BUTTON_COUNT = 26;

    /** Stick or trigger value scaled to -1..1 (triggers 0..1). */
    public double axis(int index) {
        short v = axes[index];
        return v < 0 ? v / 32768.0 : v / 32767.0;
    }

    public boolean pressed(int button) {
        return buttons[button];
    }

    /** The button's name on this kind of controller, such as "A", "Cross" or "View". */
    public String buttonName(int button) {
        boolean ps = isPlayStation(), nin = isNintendo();
        return switch (button) {
            case SOUTH -> ps ? "Cross" : nin ? "B" : "A";
            case EAST -> ps ? "Circle" : nin ? "A" : "B";
            case WEST -> ps ? "Square" : nin ? "Y" : "X";
            case NORTH -> ps ? "Triangle" : nin ? "X" : "Y";
            case BACK -> ps ? (type.equals("ps5") ? "Create" : "Share") : nin ? "−" : type.startsWith("xbox") ? "View" : "Back";
            case GUIDE -> ps ? "PS" : nin ? "Home" : type.startsWith("xbox") ? "Xbox" : "Guide";
            case START -> ps ? "Options" : nin ? "+" : type.startsWith("xbox") ? "Menu" : "Start";
            case LEFT_STICK -> ps ? "L3" : "Left stick";
            case RIGHT_STICK -> ps ? "R3" : "Right stick";
            case LEFT_SHOULDER -> ps ? "L1" : nin ? "L" : "LB";
            case RIGHT_SHOULDER -> ps ? "R1" : nin ? "R" : "RB";
            case DPAD_UP -> "Up";
            case DPAD_DOWN -> "Down";
            case DPAD_LEFT -> "Left";
            case DPAD_RIGHT -> "Right";
            case MISC1 -> ps ? "Mic" : nin ? "Capture" : type.startsWith("xbox") ? "Share" : "Misc";
            case RIGHT_PADDLE1 -> "Right paddle 1";
            case LEFT_PADDLE1 -> "Left paddle 1";
            case RIGHT_PADDLE2 -> "Right paddle 2";
            case LEFT_PADDLE2 -> "Left paddle 2";
            case TOUCHPAD -> "Touchpad";
            default -> "Misc " + (button - TOUCHPAD + 1);
        };
    }

    public String powerText() {
        String pct = battery >= 0 ? battery + "%" : "";
        return switch (power) {
            case 1 -> "Battery " + pct;
            case 2 -> "Wired";
            case 3 -> "Charging " + pct;
            case 4 -> "Charged " + pct;
            default -> "Power unknown";
        };
    }

    public String vidPid() {
        return String.format("%04x:%04x", vendor, product);
    }

    /** "LT", "L2" or "ZL" for the left trigger (side 0), and the same for the right (side 1). */
    public String triggerName(int side) {
        String s = side == 0 ? "L" : "R";
        return isNintendo() ? "Z" + s : isPlayStation() ? s + "2" : s + "T";
    }

    public boolean isPlayStation() {
        return type.startsWith("ps");
    }

    public boolean isNintendo() {
        return type.startsWith("switch") || type.contains("joycon");
    }
}
