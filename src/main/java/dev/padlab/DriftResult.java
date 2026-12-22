package dev.padlab;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/**
 * Outcome of the stick drift test: the furthest each stick strayed from the centre while
 * nobody touched it, and the dead zone that would hide it.
 *
 * @param left     left stick's furthest distance from the centre, 0..1
 * @param right    the same for the right stick
 * @param deadzone dead zone in effect when the test finished, 0..1
 */
public record DriftResult(double left, double right, double deadzone) {

    /** Every stick rests slightly off centre; less than this is normal. */
    static final double NORMAL = 0.03;
    /** Added to the measured drift: a stick doesn't settle in the same place every time. */
    static final double MARGIN = 0.03;
    /** The smallest dead zone worth suggesting, in percent. */
    static final int SMALLEST = 5;
    /** The largest, in percent: about what XInput recommends. More would cost too much of the stick's travel. */
    static final int LARGEST = 25;

    private static final int RAW_MAX = 32767;

    public enum Verdict { NONE, HIDDEN_BY_DEADZONE, BEYOND_DEADZONE }

    public Verdict verdict() {
        double worst = Math.max(left, right);
        return worst < NORMAL ? Verdict.NONE
                : worst < deadzone ? Verdict.HIDDEN_BY_DEADZONE : Verdict.BEYOND_DEADZONE;
    }

    /** Suggested dead zone for the left stick in percent, or empty if it rests too far off centre. */
    public OptionalInt suggestedLeft() {
        return suggest(left);
    }

    /** The same for the right stick. */
    public OptionalInt suggestedRight() {
        return suggest(right);
    }

    /** The sticks no sensible dead zone would help: "left", "right", both or neither. */
    public List<String> tooFarOff() {
        List<String> sticks = new ArrayList<>();
        if (suggestedLeft().isEmpty()) sticks.add("left");
        if (suggestedRight().isEmpty()) sticks.add("right");
        return sticks;
    }

    /** A sentence about the sticks in {@link #tooFarOff()}, or an empty string if there are none. */
    public String tooFarOffText() {
        List<String> sticks = tooFarOff();
        return sticks.isEmpty() ? ""
                : (sticks.size() == 2 ? "Both sticks are" : "The " + sticks.getFirst() + " stick is")
                + " too far off centre for a dead zone to fix.";
    }

    /** Plain text to paste elsewhere. Games ask for a percentage or a raw axis value, so it has both. */
    public String suggestionText(String controller) {
        return "Suggested dead zones for " + controller + "\n"
                + line("Left", suggestedLeft()) + line("Right", suggestedRight());
    }

    private static String line(String stick, OptionalInt percent) {
        return stick + " stick: " + (percent.isEmpty() ? "none, it rests too far off centre"
                : percent.getAsInt() + "% (" + Math.round(percent.getAsInt() / 100.0 * RAW_MAX) + " of " + RAW_MAX + ")")
                + "\n";
    }

    private static OptionalInt suggest(double rest) {
        // Rounded up; the tiny amount keeps 7.000000000000001 from becoming 8
        int percent = (int) Math.ceil((rest + MARGIN) * 100 - 1e-6);
        return percent > LARGEST ? OptionalInt.empty() : OptionalInt.of(Math.max(SMALLEST, percent));
    }
}
