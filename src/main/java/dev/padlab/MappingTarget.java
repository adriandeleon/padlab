package dev.padlab;

/**
 * A gamepad control the mapping wizard asks for, in the order it asks. Buttons are named by
 * position, as SDL does, so A is always the bottom one whatever is printed on it.
 */
public enum MappingTarget {
    SOUTH("a", Kind.BUTTON, GamepadState.SOUTH, "A", "Press A",
            "The bottom one of the four buttons on the right. Cross on PlayStation, B on Nintendo."),
    EAST("b", Kind.BUTTON, GamepadState.EAST, "B", "Press B",
            "The right one of the four. Circle on PlayStation, A on Nintendo."),
    WEST("x", Kind.BUTTON, GamepadState.WEST, "X", "Press X",
            "The left one of the four. Square on PlayStation, Y on Nintendo."),
    NORTH("y", Kind.BUTTON, GamepadState.NORTH, "Y", "Press Y",
            "The top one of the four. Triangle on PlayStation, X on Nintendo."),
    DPAD_UP("dpup", Kind.BUTTON, GamepadState.DPAD_UP, "D-pad up", "Press up on the D-pad", ""),
    DPAD_DOWN("dpdown", Kind.BUTTON, GamepadState.DPAD_DOWN, "D-pad down", "Press down on the D-pad", ""),
    DPAD_LEFT("dpleft", Kind.BUTTON, GamepadState.DPAD_LEFT, "D-pad left", "Press left on the D-pad", ""),
    DPAD_RIGHT("dpright", Kind.BUTTON, GamepadState.DPAD_RIGHT, "D-pad right", "Press right on the D-pad", ""),
    LEFT_SHOULDER("leftshoulder", Kind.BUTTON, GamepadState.LEFT_SHOULDER, "LB", "Press LB",
            "The upper left shoulder button. L1 on PlayStation, L on Nintendo."),
    RIGHT_SHOULDER("rightshoulder", Kind.BUTTON, GamepadState.RIGHT_SHOULDER, "RB", "Press RB",
            "The upper right shoulder button. R1 on PlayStation, R on Nintendo."),
    LEFT_TRIGGER("lefttrigger", Kind.TRIGGER, GamepadState.LEFT_TRIGGER, "LT", "Pull LT all the way",
            "The left trigger, below LB. L2 on PlayStation, ZL on Nintendo."),
    RIGHT_TRIGGER("righttrigger", Kind.TRIGGER, GamepadState.RIGHT_TRIGGER, "RT", "Pull RT all the way",
            "The right trigger, below RB. R2 on PlayStation, ZR on Nintendo."),
    BACK("back", Kind.BUTTON, GamepadState.BACK, "Back", "Press Back",
            "The small button left of the middle. Also called View, Select, Share or −."),
    START("start", Kind.BUTTON, GamepadState.START, "Start", "Press Start",
            "The small button right of the middle. Also called Menu, Options or +."),
    GUIDE("guide", Kind.BUTTON, GamepadState.GUIDE, "Guide", "Press Guide",
            "The logo button in the middle: Xbox, PS or Home. The system may react to it too."),
    LEFT_X("leftx", Kind.STICK, GamepadState.LEFT_X, "Left stick, sideways", "Push the left stick all the way right", ""),
    LEFT_Y("lefty", Kind.STICK, GamepadState.LEFT_Y, "Left stick, up/down", "Pull the left stick all the way down", ""),
    RIGHT_X("rightx", Kind.STICK, GamepadState.RIGHT_X, "Right stick, sideways", "Push the right stick all the way right", ""),
    RIGHT_Y("righty", Kind.STICK, GamepadState.RIGHT_Y, "Right stick, up/down", "Pull the right stick all the way down", ""),
    LEFT_STICK("leftstick", Kind.BUTTON, GamepadState.LEFT_STICK, "Left stick click", "Click the left stick",
            "Press straight down on it. L3 on PlayStation."),
    RIGHT_STICK("rightstick", Kind.BUTTON, GamepadState.RIGHT_STICK, "Right stick click", "Click the right stick",
            "Press straight down on it. R3 on PlayStation.");

    public enum Kind { BUTTON, TRIGGER, STICK }

    private final String field, label, prompt, detail;
    private final Kind kind;
    private final int index;

    MappingTarget(String field, Kind kind, int index, String label, String prompt, String detail) {
        this.field = field;
        this.kind = kind;
        this.index = index;
        this.label = label;
        this.prompt = prompt;
        this.detail = detail;
    }

    /** Its name in an SDL mapping, such as "leftshoulder". */
    public String field() {
        return field;
    }

    public Kind kind() {
        return kind;
    }

    /** The SDL_GamepadButton, or the SDL_GamepadAxis of a stick or trigger. */
    public int index() {
        return index;
    }

    public String label() {
        return label;
    }

    /** What to do, such as "Press A". */
    public String prompt() {
        return prompt;
    }

    /** Where it is and what else it's called, or "". */
    public String detail() {
        return detail;
    }
}
