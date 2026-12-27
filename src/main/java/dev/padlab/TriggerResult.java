package dev.padlab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What {@link TriggerTest} found out about one trigger. All positions are 0..1.
 *
 * @param pulls    slow pulls it's based on
 * @param digital  it only ever reports 0 or 1, like a button; the rest then says nothing
 * @param furthest furthest press
 * @param rest     where it rested after being let go; the worst time
 * @param skips    parts of the travel it never reported, in any pull
 * @param jumps    sudden changes outside those parts
 * @param flats    where it stopped for a moment in nearly every pull
 */
public record TriggerResult(int pulls, boolean digital, double furthest, double rest,
                            List<Range> skips, int jumps, List<Double> flats) {

    public record Range(double from, double to) {
    }

    /** Resting further out than this isn't a full return. */
    static final double RESTS_AT_ZERO = 0.02;

    public TriggerResult {
        skips = List.copyOf(skips);
        flats = List.copyOf(flats);
    }

    /** Whether the value followed every pull evenly. */
    public boolean smooth() {
        return digital || skips.isEmpty() && jumps == 0 && flats.isEmpty();
    }

    public boolean returns() {
        return rest <= RESTS_AT_ZERO;
    }

    public boolean full() {
        return furthest >= TestReport.FULL_PRESS;
    }

    /** Share of the travel it never reported. */
    public double skipped() {
        return skips.stream().mapToDouble(r -> r.to - r.from).sum();
    }

    /** What's wrong with it, each as the rest of a sentence that starts with the trigger's name. */
    public List<String> problems() {
        List<String> p = new ArrayList<>();
        if (!digital) {
            for (Range r : skips) p.add("skips from " + percent(r.from) + " to " + percent(r.to) + " in every pull");
            if (jumps > 0) p.add("jumped " + (jumps == 1 ? "once" : jumps + " times") + " during " + pulls + " slow pulls");
            for (double f : flats) p.add("stops at about " + percent(f) + " for a moment in nearly every pull");
        }
        if (!returns()) p.add("rested at " + percent(rest) + " after being let go");
        return p;
    }

    private static String percent(double v) {
        return String.format(Locale.ROOT, "%.0f%%", v * 100);
    }
}
