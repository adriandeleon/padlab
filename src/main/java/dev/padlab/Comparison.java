package dev.padlab;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Two tests of a controller side by side. No measurement comes out exactly the same twice, so
 * small differences count as the same.
 */
public record Comparison(SavedTest before, SavedTest after, List<Row> rows) {

    public enum Change {
        BETTER("Better"), WORSE("Worse"), SAME("About the same"),
        /** One of them doesn't have the result. */
        UNKNOWN("Can't compare");

        private final String text;

        Change(String text) {
            this.text = text;
        }

        public String text() {
            return text;
        }
    }

    public record Row(String test, String before, String after, Change change) {
    }

    // Differences up to these count as the same
    /** A stick doesn't settle in the same place every time. */
    static final double DRIFT = 0.015;
    static final double ERROR = 0.01, REACH = 0.02, PRESS = 0.01, REST = 0.01, SKIPPED = 0.03;
    /** As a fraction of the rate. */
    static final double RATE = 0.05;
    /** Share of directions a stick must have covered for its outline to be comparable. */
    static final double COVERED = 0.9;

    private static final String NOT_TESTED = "not tested";

    /** @param pad the controller, for the names of its buttons */
    public static Comparison of(SavedTest before, SavedTest after, GamepadState pad) {
        List<Row> r = new ArrayList<>();
        lower(r, "Left stick drift", before.driftLeft(), after.driftLeft(), DRIFT);
        lower(r, "Right stick drift", before.driftRight(), after.driftRight(), DRIFT);
        circle(r, "Left stick", before.circleLeft(), after.circleLeft());
        circle(r, "Right stick", before.circleRight(), after.circleRight());
        higher(r, pad.triggerName(0) + " furthest press", before.peakLeft(), after.peakLeft());
        higher(r, pad.triggerName(1) + " furthest press", before.peakRight(), after.peakRight());
        travel(r, pad.triggerName(0), before.travelLeft(), after.travelLeft());
        travel(r, pad.triggerName(1), before.travelRight(), after.travelRight());
        Double a = before.pollingHz(), b = after.pollingHz();
        if (a != null || b != null) {
            r.add(new Row("Polling rate", hz(a), hz(b), a == null || b == null ? Change.UNKNOWN
                    : change(b - a, a * RATE)));
        }
        buttons(r, before, after, pad);
        return new Comparison(before, after, List.copyOf(r));
    }

    private static void lower(List<Row> r, String name, Double a, Double b, double same) {
        if (a == null && b == null) return;
        r.add(new Row(name, percent(a), percent(b), a == null || b == null ? Change.UNKNOWN : change(a - b, same)));
    }

    private static void higher(List<Row> r, String name, Double a, Double b) {
        if (a == null && b == null) return;
        r.add(new Row(name, percent(a), percent(b), a == null || b == null ? Change.UNKNOWN : change(b - a, PRESS)));
    }

    private static void circle(List<Row> r, String stick, SavedTest.Circle a, SavedTest.Circle b) {
        if (a == null && b == null) return;
        boolean both = a != null && b != null && a.coverage() >= COVERED && b.coverage() >= COVERED;
        r.add(new Row(stick + " circularity error", circleText(a, a == null ? 0 : a.error()),
                circleText(b, b == null ? 0 : b.error()), both ? change(a.error() - b.error(), ERROR) : Change.UNKNOWN));
        r.add(new Row(stick + " shortest reach", circleText(a, a == null ? 0 : a.shortest()),
                circleText(b, b == null ? 0 : b.shortest()), both ? change(b.shortest() - a.shortest(), REACH) : Change.UNKNOWN));
    }

    private static void travel(List<Row> r, String trigger, SavedTest.Travel a, SavedTest.Travel b) {
        if (a == null && b == null) return;
        Change c;
        if (a == null || b == null || a.digital() != b.digital()) c = Change.UNKNOWN;
        else if (a.smooth() != b.smooth()) c = b.smooth() ? Change.BETTER : Change.WORSE;
        else c = change(a.skipped() - b.skipped(), SKIPPED);
        r.add(new Row(trigger + " slow pulls", travelText(a), travelText(b), c));
        lower(r, trigger + " rests at", a == null ? null : a.rest(), b == null ? null : b.rest(), REST);
    }

    private static String travelText(SavedTest.Travel t) {
        if (t == null) return NOT_TESTED;
        if (t.digital()) return "like a button";
        if (t.smooth()) return "smooth";
        List<String> s = new ArrayList<>();
        if (t.skipped() > 0) s.add(String.format(Locale.ROOT, "skips %.0f%%", t.skipped() * 100));
        if (t.jumps() > 0) s.add(t.jumps() + (t.jumps() == 1 ? " jump" : " jumps"));
        if (t.flats() > 0) s.add(t.flats() + (t.flats() == 1 ? " stop" : " stops"));
        return String.join(", ", s);
    }

    private static String circleText(SavedTest.Circle c, double value) {
        if (c == null) return NOT_TESTED;
        return percent(value) + (c.coverage() < COVERED
                ? String.format(Locale.ROOT, " (%.0f%% of directions)", c.coverage() * 100) : "");
    }

    /** How many responded, then each one that chatters or that responded only once. */
    private static void buttons(List<Row> r, SavedTest before, SavedTest after, GamepadState pad) {
        if (before.chatter().isEmpty() && after.chatter().isEmpty()) return;
        r.add(new Row("Buttons that responded", count(before), count(after),
                before.chatter().keySet().equals(after.chatter().keySet()) ? Change.SAME : Change.UNKNOWN));
        for (int b : ButtonTest.ORDER) {
            Integer x = before.chatter().get(b), y = after.chatter().get(b);
            if (x == null && y == null) continue;
            boolean notable = x == null || y == null ? !before.chatter().isEmpty() && !after.chatter().isEmpty() : x + y > 0;
            if (!notable) continue;
            Change c = x == null || y == null ? Change.UNKNOWN
                    : x > 0 == y > 0 ? Change.SAME : y > 0 ? Change.WORSE : Change.BETTER;
            r.add(new Row(pad.buttonName(b) + " button", button(x), button(y), c));
        }
    }

    private static String count(SavedTest t) {
        return t.chatter().isEmpty() ? NOT_TESTED : String.valueOf(t.chatter().size());
    }

    private static String button(Integer chatter) {
        return chatter == null ? "not pressed" : chatter == 0 ? "works" : "chatters (×" + chatter + ")";
    }

    /** @param gain how much better it got, negative for worse */
    private static Change change(double gain, double same) {
        return Math.abs(gain) <= same + 1e-9 ? Change.SAME : gain > 0 ? Change.BETTER : Change.WORSE;
    }

    private static String percent(Double v) {
        return v == null ? NOT_TESTED : String.format(Locale.ROOT, "%.1f%%", v * 100);
    }

    private static String hz(Double v) {
        return v == null ? NOT_TESTED : String.format(Locale.ROOT, "%.0f Hz", v);
    }

    // ------------------------------------------------------------------ text

    /** Such as "1 worse, 2 better, 6 about the same, 1 can't be compared". */
    public String summary() {
        if (rows.isEmpty()) return "Neither test has any results";
        List<String> parts = new ArrayList<>();
        part(parts, Change.WORSE, "worse");
        part(parts, Change.BETTER, "better");
        part(parts, Change.SAME, "about the same");
        part(parts, Change.UNKNOWN, "can't be compared");
        return String.join(", ", parts);
    }

    private void part(List<String> parts, Change c, String text) {
        if (count(c) > 0) parts.add(count(c) + " " + text);
    }

    public long count(Change c) {
        return rows.stream().filter(r -> r.change() == c).count();
    }

    public String markdown() {
        StringBuilder t = new StringBuilder("# Controller comparison: ").append(TestReport.escape(after.controller()))
                .append("\n\n- Before: ").append(describe(before)).append("\n- After: ").append(describe(after))
                .append("\n- Result: ").append(summary()).append("\n\n| Test | Before | After | Change |\n|---|---|---|---|\n");
        for (Row r : rows) {
            t.append("| ").append(String.join(" | ", r.test(), r.before(), r.after(), r.change().text())).append(" |\n");
        }
        return t.append("\nSmall differences count as about the same, because no measurement comes out exactly the same twice.\n")
                .toString();
    }

    private static String describe(SavedTest s) {
        return s.time().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT))
                + (s.note().isEmpty() ? "" : ", " + TestReport.escape(s.note()));
    }
}
