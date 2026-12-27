package dev.padlab;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The raw input a gamepad control is mapped to.
 *
 * @param index     the button's, axis's or hat's number, from 0
 * @param direction for a hat, the {@link JoystickState#UP} .. {@link JoystickState#LEFT} bit; for an axis, 1 or -1
 *                  if only the half on that side of the centre is used, 0 for the whole axis; 0 for a button
 * @param inverted  for a whole axis: it runs from its highest value to its lowest
 */
public record Binding(Kind kind, int index, int direction, boolean inverted) {

    public enum Kind { BUTTON, HAT, AXIS }

    public static Binding button(int index) {
        return new Binding(Kind.BUTTON, index, 0, false);
    }

    public static Binding hat(int index, int direction) {
        return new Binding(Kind.HAT, index, direction, false);
    }

    /** All of an axis: a stick, or a trigger that rests at one end. */
    public static Binding axis(int index, boolean inverted) {
        return new Binding(Kind.AXIS, index, 0, inverted);
    }

    /** One side of an axis that rests in the middle. */
    public static Binding halfAxis(int index, int side) {
        return new Binding(Kind.AXIS, index, side, false);
    }

    /** As SDL writes it in a mapping: "b3", "h0.1", "a2", "a2~", "+a4". */
    public String sdl() {
        return switch (kind) {
            case BUTTON -> "b" + index;
            case HAT -> "h" + index + "." + direction;
            case AXIS -> (direction > 0 ? "+" : direction < 0 ? "-" : "") + "a" + index + (inverted ? "~" : "");
        };
    }

    private static final Pattern SDL = Pattern.compile("b(\\d+)|h(\\d+)\\.([1248])|([+-]?)a(\\d+)(~?)");

    /** Reads what {@link #sdl()} writes; null if it's something PadLab doesn't use, such as a reversed half axis. */
    public static Binding parse(String sdl) {
        Matcher m = SDL.matcher(sdl);
        if (!m.matches()) return null;
        if (m.group(1) != null) return button(Integer.parseInt(m.group(1)));
        if (m.group(2) != null) return hat(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        int axis = Integer.parseInt(m.group(5));
        boolean inverted = !m.group(6).isEmpty();
        if (m.group(4).isEmpty()) return axis(axis, inverted);
        return inverted ? null : halfAxis(axis, m.group(4).equals("+") ? 1 : -1);
    }

    /** For people: "Button 3", "Hat 0 up", "Axis 2, reversed". */
    public String text() {
        return switch (kind) {
            case BUTTON -> "Button " + index;
            case HAT -> "Hat " + index + switch (direction) {
                case JoystickState.UP -> " up";
                case JoystickState.RIGHT -> " right";
                case JoystickState.DOWN -> " down";
                default -> " left";
            };
            case AXIS -> "Axis " + index + (direction > 0 ? ", upper half" : direction < 0 ? ", lower half" : "")
                    + (inverted ? ", reversed" : "");
        };
    }

    /** Whether using both would make one movement do two things. */
    public boolean overlaps(Binding other) {
        if (kind != other.kind || index != other.index) return false;
        return kind == Kind.BUTTON || direction == other.direction
                || kind == Kind.AXIS && (direction == 0 || other.direction == 0);
    }

    /** How far the input is pressed, 0..1, from its resting end or the centre of its half axis. */
    public double pressed(JoystickState s) {
        return switch (kind) {
            case BUTTON -> index < s.buttons().length && s.buttons()[index] ? 1 : 0;
            case HAT -> index < s.hats().length && (s.hats()[index] & direction) != 0 ? 1 : 0;
            case AXIS -> {
                double v = value(s);
                yield direction == 0 ? (v + 1) / 2 : Math.max(0, v * direction);
            }
        };
    }

    /** The axis's value, -1..1, the right way round. */
    public double value(JoystickState s) {
        double v = index < s.axes().length ? JoystickState.scaled(s.axes()[index]) : 0;
        return inverted ? -v : v;
    }
}
