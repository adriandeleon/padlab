package dev.padlab;

/**
 * Outcome of the stick drift test: the furthest each stick strayed from the centre while
 * nobody touched it.
 *
 * @param left     left stick's furthest distance from the centre, 0..1
 * @param right    the same for the right stick
 * @param deadzone dead zone in effect when the test finished, 0..1
 */
public record DriftResult(double left, double right, double deadzone) {

    /** Every stick rests slightly off centre; less than this is normal. */
    static final double NORMAL = 0.03;

    public enum Verdict { NONE, HIDDEN_BY_DEADZONE, BEYOND_DEADZONE }

    public Verdict verdict() {
        double worst = Math.max(left, right);
        return worst < NORMAL ? Verdict.NONE
                : worst < deadzone ? Verdict.HIDDEN_BY_DEADZONE : Verdict.BEYOND_DEADZONE;
    }
}
