package dev.padlab;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;

import static dev.padlab.ButtonTest.LT;
import static dev.padlab.ButtonTest.RT;

/**
 * A Markdown report of everything measured for one controller. Tests that weren't run are
 * listed as such, so a missing result is never mistaken for a good one. It is meant to be
 * shared, so it leaves out file paths and anything else about the user.
 *
 * @param drift   result of the drift test, or null if it wasn't run
 * @param circleL left stick's circularity; not tested if nothing was recorded
 * @param circleR the same for the right stick
 * @param rate    result of the polling-rate measurement, or null if it wasn't run
 * @param buttons button checklist and log
 * @param peakL   furthest the left trigger was pressed, 0..1
 * @param peakR   the same for the right trigger
 * @param travelL result of the trigger test for the left trigger, or null if it wasn't run
 * @param travelR the same for the right trigger
 */
public record TestReport(GamepadState pad, LocalDateTime time, String appVersion, String sdlVersion, String os,
                         DriftResult drift, CircularityTest circleL, CircularityTest circleR, PollingRate rate,
                         ButtonTest buttons, double peakL, double peakR,
                         TriggerResult travelL, TriggerResult travelR) {

    private static final String NOT_TESTED = "Not tested.\n";
    /** A trigger that peaks below this didn't reach the end of its travel. */
    static final double FULL_PRESS = 0.99;

    public String markdown() {
        StringBuilder t = new StringBuilder();
        t.append("# Controller test report: ").append(escape(pad.name())).append("\n\n");
        t.append("Tested on ").append(time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)))
                .append(" with PadLab ").append(appVersion).append(", SDL ").append(sdlVersion)
                .append(", ").append(os).append(".\n\n");

        t.append("## Summary\n\n");
        List<String> findings = findings();
        List<String> skipped = notTested();
        for (String f : findings) t.append("- ").append(f).append('\n');
        if (findings.isEmpty()) {
            t.append(nothingRun() ? "- No tests were run.\n" : "- No problems found in the tests that were run.\n");
        }
        if (!skipped.isEmpty()) t.append("- Not tested: ").append(String.join(", ", skipped)).append(".\n");

        t.append("\n## Controller\n\n| | |\n|---|---|\n");
        row(t, "Name", escape(pad.name()));
        row(t, "Type", pad.type().isEmpty() ? "generic" : pad.type());
        row(t, "USB ID", pad.vidPid());
        row(t, "Power", pad.powerText().trim().replace("Power unknown", "unknown"));
        row(t, "Motion sensors", motion());
        row(t, "Touchpad", pad.touchpads() > 0 ? "yes" : "no");

        t.append("\n## Buttons\n\n");
        buttons(t);
        if (pad.triggers()) {
            t.append("\n## Triggers\n\n");
            if (peakL == 0 && peakR == 0 && travelL == null && travelR == null) {
                t.append(NOT_TESTED);
            } else {
                t.append("| Trigger | Furthest press | Slow pulls | Rests at |\n|---|---|---|---|\n");
                trigger(t, 0, peakL, travelL);
                trigger(t, 1, peakR, travelR);
            }
        }
        t.append("\n## Stick drift\n\n");
        if (drift == null) {
            t.append(NOT_TESTED);
        } else {
            t.append("| Stick | Furthest from centre at rest | Suggested dead zone |\n|---|---|---|\n");
            row(t, "Left", percent(drift.left()), suggested(drift.suggestedLeft()));
            row(t, "Right", percent(drift.right()), suggested(drift.suggestedRight()));
            t.append("\n").append(switch (drift.verdict()) {
                case NONE -> "No drift.";
                case HIDDEN_BY_DEADZONE -> "Some drift, hidden by the " + whole(drift.deadzone()) + " dead zone.";
                case BEYOND_DEADZONE -> "Drift beyond the " + whole(drift.deadzone()) + " dead zone.";
            }).append('\n');
        }
        t.append("\n## Stick circularity\n\n");
        if (circleL.coverage() == 0 && circleR.coverage() == 0) {
            t.append(NOT_TESTED);
        } else {
            t.append("| Stick | Average error | Shortest reach | Longest reach | Directions covered |\n|---|---|---|---|---|\n");
            circle(t, "Left", circleL);
            circle(t, "Right", circleR);
            t.append("\nAverage error is how far the outline strays from a perfect circle; 0% is perfect.\n");
        }
        t.append("\n## Polling rate\n\n");
        if (rate == null) {
            t.append(NOT_TESTED);
        } else {
            t.append(format("%.0f Hz: a report every %.2f ms (range %.2f–%.2f ms, jitter %.2f ms, %d reports).%n",
                    rate.hz(), rate.medianMs(), rate.minMs(), rate.maxMs(), rate.jitterMs(), rate.reports()));
        }
        return t.toString();
    }

    /** A file name such as {@code padlab-xbox-360-controller-2026-12-21-2130.md}. */
    public String fileName() {
        String name = pad.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (name.length() > 60) name = name.substring(0, 60);
        return "padlab-" + (name.isEmpty() ? "controller" : name) + "-"
                + time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT)) + ".md";
    }

    /** What looks wrong, most serious first. */
    private List<String> findings() {
        List<String> f = new ArrayList<>();
        for (int b : ButtonTest.ORDER) {
            if (b >= 0 && buttons.chatter(b) > 0) {
                f.add("**" + pad.buttonName(b) + " chatters**: " + buttons.chatter(b)
                        + (buttons.chatter(b) == 1 ? " press" : " presses") + " registered within "
                        + ButtonTest.CHATTER_NANOS / 1_000_000 + " ms of a release, usually a worn switch.");
            }
        }
        if (drift != null) {
            boolean beyond = drift.verdict() == DriftResult.Verdict.BEYOND_DEADZONE;
            if (beyond || !drift.tooFarOff().isEmpty()) {
                f.add(("**Stick drift**: left " + percent(drift.left()) + ", right " + percent(drift.right())
                        + " at rest, " + (beyond ? "beyond the " : "hidden by the ") + whole(drift.deadzone())
                        + " dead zone. " + drift.tooFarOffText()).trim());
            }
        }
        shortReach(f, "Left", circleL);
        shortReach(f, "Right", circleR);
        if (pad.triggers()) {
            shortPress(f, pad.triggerName(0), peakL);
            shortPress(f, pad.triggerName(1), peakR);
            travel(f, pad.triggerName(0), travelL);
            travel(f, pad.triggerName(1), travelR);
        }
        return f;
    }

    private static void shortReach(List<String> f, String stick, CircularityTest c) {
        if (c.coverage() > 0 && c.minReach() < CircularityTest.SHORT_REACH) {
            f.add("**" + stick + " stick falls short**: it reaches only " + percent(c.minReach())
                    + " of full travel in some directions.");
        }
    }

    private static void shortPress(List<String> f, String trigger, double peak) {
        if (peak >= ButtonTest.TRIGGER_TESTED && peak < FULL_PRESS) {
            f.add("**" + trigger + " peaked at " + percent(peak) + "**: either it wasn't pressed all the way, "
                    + "or it falls short of full travel.");
        }
    }

    private static void travel(List<String> f, String trigger, TriggerResult r) {
        if (r == null) return;
        for (String problem : r.problems()) f.add("**" + trigger + "** " + problem + ".");
    }

    private List<String> notTested() {
        List<String> n = new ArrayList<>();
        List<String> left = untestedControls();
        if (left.size() == controls().size()) n.add("buttons");
        else if (!left.isEmpty()) n.add(left.size() + (left.size() == 1 ? " button or trigger" : " buttons or triggers"));
        if (drift == null) n.add("stick drift");
        if (circleL.coverage() == 0 && circleR.coverage() == 0) n.add("stick circularity");
        else if (circleL.coverage() == 0) n.add("left stick circularity");
        else if (circleR.coverage() == 0) n.add("right stick circularity");
        if (rate == null) n.add("polling rate");
        if (pad.triggers()) {
            if (travelL == null && travelR == null) n.add("trigger travel");
            else if (travelL == null) n.add(pad.triggerName(0) + " travel");
            else if (travelR == null) n.add(pad.triggerName(1) + " travel");
        }
        return n;
    }

    private boolean nothingRun() {
        return drift == null && rate == null && travelL == null && travelR == null && circleL.coverage() == 0 && circleR.coverage() == 0
                && untestedControls().size() == controls().size();
    }

    private void buttons(StringBuilder t) {
        List<Integer> all = controls();
        List<String> left = untestedControls();
        if (all.isEmpty()) {
            t.append("SDL reports no buttons for this controller.\n");
            return;
        }
        if (left.size() == all.size()) {
            t.append(NOT_TESTED);
            return;
        }
        t.append(all.size() - left.size()).append(" of ").append(all.size()).append(" buttons and triggers responded, ")
                .append(buttons.presses()).append(buttons.presses() == 1 ? " button press" : " button presses")
                .append(" in total.\n\n| Control | Result |\n|---|---|\n");
        for (int b : all) {
            String result = !tested(b) ? "not pressed"
                    : b >= 0 && buttons.chatter(b) > 0 ? "chatters (×" + buttons.chatter(b) + ")" : "works";
            row(t, name(b), result);
        }
    }

    /** The buttons and triggers this controller has, in checklist order. */
    private List<Integer> controls() {
        List<Integer> c = new ArrayList<>();
        for (int b : ButtonTest.ORDER) {
            if (b == LT || b == RT ? pad.triggers() : pad.present()[b]) c.add(b);
        }
        return c;
    }

    private List<String> untestedControls() {
        return controls().stream().filter(b -> !tested(b)).map(this::name).toList();
    }

    private boolean tested(int b) {
        return b == LT ? buttons.triggerTested(0) : b == RT ? buttons.triggerTested(1) : buttons.tested(b);
    }

    private String name(int b) {
        return b == LT ? pad.triggerName(0) : b == RT ? pad.triggerName(1) : pad.buttonName(b);
    }

    private String motion() {
        GamepadState.Motion m = pad.motion();
        if (m == null) return "no";
        List<String> s = new ArrayList<>();
        if (m.hasGyro()) s.add("gyroscope" + hz(m.gyroRate()));
        if (m.hasAccel()) s.add("accelerometer" + hz(m.accelRate()));
        return String.join(", ", s);
    }

    private static String hz(float rate) {
        return rate > 0 ? format(" (%.0f Hz)", rate) : "";
    }

    private static void circle(StringBuilder t, String stick, CircularityTest c) {
        if (c.coverage() == 0) {
            row(t, stick, "not tested", "", "", "");
        } else {
            row(t, stick, percent(c.averageError()), percent(c.minReach()), percent(c.maxReach()), whole(c.coverage()));
        }
    }

    private void trigger(StringBuilder t, int side, double peak, TriggerResult r) {
        row(t, pad.triggerName(side), press(peak), r == null ? "not tested" : r.digital() ? "only 0% or 100%, like a button"
                : r.smooth() ? "smooth" : "not smooth, see the summary", r == null ? "" : percent(r.rest()));
    }

    private static String suggested(OptionalInt percent) {
        return percent.isEmpty() ? "none, too far off centre" : percent.getAsInt() + "%";
    }

    private static String press(double peak) {
        return peak == 0 ? "not pressed" : percent(peak);
    }

    private static void row(StringBuilder t, String... cells) {
        t.append("| ").append(String.join(" | ", cells)).append(" |\n");
    }

    private static String percent(double v) {
        return format("%.1f%%", v * 100);
    }

    private static String whole(double v) {
        return format("%.0f%%", v * 100);
    }

    /** Always the same number format, whatever the system's language. */
    private static String format(String pattern, Object... args) {
        return String.format(Locale.ROOT, pattern.replace("%n", "\n"), args);
    }

    /** Controller names come from the device, so keep them from being read as Markdown. */
    static String escape(String text) {
        return text.replaceAll("\\s+", " ").trim().replaceAll("([\\\\`*_\\[\\]<>|#])", "\\\\$1");
    }
}
