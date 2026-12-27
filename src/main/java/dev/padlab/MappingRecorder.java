package dev.padlab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Works out a gamepad mapping from what the player does: for each control in turn, it waits for
 * an input to move and come back to rest, and picks the one that fits.
 * <p>
 * It decides after the input is released, because only then is it known where an axis rests, which
 * tells a trigger (rests at one end) from a stick (rests in the middle), and because some
 * triggers are both a button and an axis, of which the axis comes later.
 */
public final class MappingRecorder {

    public enum Phase {
        /** Nothing is pressed yet. */
        WAITING,
        /** Something is; its control is mapped when it's let go. */
        HELD,
        /** Moving to another control, but something is still held down. */
        SETTLING,
        /** Every control was asked for. */
        DONE
    }

    /** How far an axis must move from its rest to count, a quarter of its range. */
    static final int THRESHOLD = 16384;
    /** An axis this close to where it was counts as back, or as not moving. */
    static final int STILL = 2000;
    /** How long everything must stay released, so a bouncing switch or stick doesn't end it early. */
    static final long RELEASED_NANOS = 120_000_000L;
    /** The same if an axis stopped somewhere else than where it started, such as a half-released trigger. */
    static final long RESTS_ELSEWHERE_NANOS = 700_000_000L;
    /** The same between controls, for a switch or lever that was left in another place. */
    static final long LEFT_ELSEWHERE_NANOS = 2_000_000_000L;

    private final List<MappingTarget> targets;
    private final Map<MappingTarget, Binding> bindings = new EnumMap<>(MappingTarget.class);
    private int position;
    private boolean redoing;            // one control only, then back to the overview
    private Phase phase = Phase.WAITING;
    private String problem = "";

    // Where everything rests
    private short[] restAxes;
    private boolean[] restButtons;
    private byte[] restHats;
    // What was used since something was first pressed
    private final List<Binding> pressed = new ArrayList<>();       // buttons and hats, in order
    private int[] side;                 // which way each axis went, 0 if it hasn't moved enough
    private short[] peak;               // and how far
    // Since when everything has been released and still, and where the axes were then
    private long stillSince = -1;
    private short[] stillAxes;

    /** @param known a mapping to start from, which goes straight to being done; empty to ask for everything */
    public MappingRecorder(JoystickState first, Map<MappingTarget, Binding> known) {
        this(first);
        if (known.isEmpty()) return;
        bindings.putAll(known);
        finish();
    }

    public MappingRecorder(JoystickState first) {
        targets = List.of(MappingTarget.values()).stream()
                .filter(t -> t.kind() != MappingTarget.Kind.STICK || first.axes().length > 0).toList();
        rest(first);
        forgetUsed();
    }

    // ------------------------------------------------------------------ state

    public Phase phase() {
        return phase;
    }

    /** The control being asked for, or null when done. */
    public MappingTarget current() {
        return phase == Phase.DONE ? null : targets.get(position);
    }

    public List<MappingTarget> targets() {
        return targets;
    }

    /** How many controls come before the current one. */
    public int position() {
        return position;
    }

    public boolean redoing() {
        return redoing;
    }

    /** Why the last input wasn't accepted, or "". */
    public String problem() {
        return problem;
    }

    public Map<MappingTarget, Binding> bindings() {
        return Collections.unmodifiableMap(bindings);
    }

    // ------------------------------------------------------------------ moving between controls

    /** Leaves the current control unmapped. */
    public void skip() {
        if (phase == Phase.DONE) return;
        bindings.remove(current());
        next();
    }

    /** Asks for the previous control again. */
    public void back() {
        if (redoing) {
            finish();
        } else if (phase == Phase.DONE) {
            go(targets.size() - 1);
        } else if (position > 0) {
            go(position - 1);
        }
    }

    /** Asks for one control again, then goes back to being done. */
    public void redo(MappingTarget target) {
        redoing = true;
        go(targets.indexOf(target));
    }

    /** Leaves the current control and the rest as they are. */
    public void finish() {
        redoing = false;
        problem = "";
        phase = Phase.DONE;
    }

    public void restart() {
        bindings.clear();
        redoing = false;
        go(0);
    }

    private void next() {
        if (redoing || position == targets.size() - 1) finish();
        else go(position + 1);
    }

    private void go(int to) {
        position = to;
        problem = "";
        // If something may be held down, wait for it to be released: it wasn't meant for this control
        phase = phase == Phase.WAITING ? Phase.WAITING : Phase.SETTLING;
        stillSince = -1;
    }

    // ------------------------------------------------------------------ input

    /** Takes the device's latest state. Call it at least 30 times a second. */
    public void update(JoystickState s, long nanos) {
        switch (phase) {
            case WAITING -> {
                // A switch that was on, and is now off, can be used again
                for (int i = 0; i < restButtons.length; i++) restButtons[i] &= s.buttons()[i];
                for (int i = 0; i < restHats.length; i++) restHats[i] &= s.hats()[i];
                if (!moved(s)) return;
                phase = Phase.HELD;
                problem = "";
                forgetUsed();
                track(s);
            }
            case HELD -> {
                track(s);
                if (still(s, nanos, released(s), RESTS_ELSEWHERE_NANOS)) {
                    Binding found = choose(s);
                    rest(s);
                    phase = Phase.WAITING;
                    if (found != null) {
                        bindings.put(current(), found);
                        next();
                    }
                }
            }
            case SETTLING -> {
                // Either it's back where it was, or it has stopped somewhere: a switch or lever that stays put
                track(s);
                if (still(s, nanos, true, LEFT_ELSEWHERE_NANOS)) {
                    rest(s);
                    phase = Phase.WAITING;
                }
            }
            case DONE -> { }
        }
    }

    private void forgetUsed() {
        pressed.clear();
        side = new int[restAxes.length];
        peak = restAxes.clone();
        stillSince = -1;
    }

    private void rest(JoystickState s) {
        restAxes = s.axes().clone();
        restButtons = s.buttons().clone();
        restHats = s.hats().clone();
    }

    private boolean moved(JoystickState s) {
        for (int i = 0; i < restButtons.length; i++) if (s.buttons()[i] && !restButtons[i]) return true;
        for (int i = 0; i < restHats.length; i++) if ((s.hats()[i] & ~restHats[i]) != 0) return true;
        for (int i = 0; i < restAxes.length; i++) if (Math.abs(s.axes()[i] - restAxes[i]) > THRESHOLD) return true;
        return false;
    }

    /** Remembers every input that was used, and how far each axis went the way it first moved. */
    private void track(JoystickState s) {
        for (int i = 0; i < restButtons.length; i++) {
            if (s.buttons()[i] && !restButtons[i]) add(Binding.button(i));
        }
        for (int i = 0; i < restHats.length; i++) {
            int used = s.hats()[i] & ~restHats[i];
            if (Integer.bitCount(used) == 1) add(Binding.hat(i, used));      // a diagonal could be either
        }
        for (int i = 0; i < restAxes.length; i++) {
            short v = s.axes()[i];
            if (side[i] == 0 && Math.abs(v - restAxes[i]) > THRESHOLD) side[i] = v > restAxes[i] ? 1 : -1;
            if (side[i] != 0 && (v - peak[i]) * side[i] > 0) peak[i] = v;
        }
    }

    private void add(Binding b) {
        if (!pressed.contains(b)) pressed.add(b);
    }

    private boolean released(JoystickState s) {
        for (int i = 0; i < restButtons.length; i++) if (s.buttons()[i] && !restButtons[i]) return false;
        for (int i = 0; i < restHats.length; i++) if ((s.hats()[i] & ~restHats[i]) != 0) return false;
        for (int i = 0; i < restAxes.length; i++) {
            if (side[i] != 0 && Math.abs(peak[i] - s.axes()[i]) < Math.abs(peak[i] - restAxes[i]) / 2) return false;
        }
        return true;
    }

    /** Whether it has been released, and its axes have stood still, for long enough. */
    private boolean still(JoystickState s, long nanos, boolean released, long elsewhereNanos) {
        if (!released) {
            stillSince = -1;
            return false;
        }
        if (stillSince < 0 || !near(s.axes(), stillAxes)) {
            stillSince = nanos;
            stillAxes = s.axes().clone();
        }
        boolean back = near(s.axes(), restAxes) && !moved(s);
        return nanos - stillSince >= (back ? RELEASED_NANOS : elsewhereNanos);
    }

    /** Compares the axes that were used; others may never stand still, such as an accelerometer's. */
    private boolean near(short[] a, short[] b) {
        for (int i = 0; i < a.length; i++) if (side[i] != 0 && Math.abs(a[i] - b[i]) > STILL) return false;
        return true;
    }

    // ------------------------------------------------------------------ choosing

    /** The input for the current control, or null and a {@link #problem()} if none will do. */
    private Binding choose(JoystickState released) {
        MappingTarget target = current();
        List<Binding> axes = axes(target, released);
        List<Binding> candidates = new ArrayList<>(switch (target.kind()) {
            case STICK -> axes;
            case TRIGGER -> axes.isEmpty() ? pressed : axes;
            case BUTTON -> pressed.isEmpty() ? axes : pressed;
        });
        if (candidates.isEmpty()) {
            problem = target.kind() == MappingTarget.Kind.STICK
                    ? "That's a button, not a stick. Push the stick itself, or skip this one."
                    : "That was a diagonal. Press one direction only.";
            return null;
        }
        // A stick pushed not quite straight moves both its axes, so the second may be the right one
        int tries = target.kind() == MappingTarget.Kind.STICK ? candidates.size() : 1;
        for (Binding b : candidates.subList(0, tries)) {
            if (user(b, target) == null) return b;
        }
        Binding first = candidates.getFirst();
        problem = first.text() + " is already used for " + user(first, target).label()
                + ". Use a different one, or skip this.";
        return null;
    }

    /** Which other control uses the input, or null. */
    private MappingTarget user(Binding b, MappingTarget except) {
        return bindings.entrySet().stream().filter(e -> e.getKey() != except && e.getValue().overlaps(b))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** The axes that moved, furthest first, as they'd be used for the control. */
    private List<Binding> axes(MappingTarget target, JoystickState released) {
        List<Integer> moved = new ArrayList<>();
        for (int i = 0; i < side.length; i++) if (side[i] != 0) moved.add(i);
        moved.sort((a, b) -> Math.abs(peak[b] - restAxes[b]) - Math.abs(peak[a] - restAxes[a]));
        return moved.stream().map(i -> {
            if (target.kind() == MappingTarget.Kind.STICK) return Binding.axis(i, side[i] < 0);
            double rest = JoystickState.scaled(released.axes()[i]);
            return Math.abs(rest) > 0.5 ? Binding.axis(i, rest > 0) : Binding.halfAxis(i, side[i]);
        }).toList();
    }
}
