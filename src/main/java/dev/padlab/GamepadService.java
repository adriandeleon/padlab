package dev.padlab;

import dev.padlab.sdl.Sdl3;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Owns SDL3 and polls every connected controller on a single background thread.
 * The UI reads {@link #snapshot()} from its own thread; commands such as rumble are
 * queued and run on the poller thread, because SDL's gamepad API is not thread-safe.
 */
public final class GamepadService implements AutoCloseable {

    private static final long POLL_NANOS = TimeUnit.SECONDS.toNanos(1) / 250;   // 250 Hz
    private static final long POWER_NANOS = TimeUnit.SECONDS.toNanos(2);
    /** Loop period while measuring the polling rate, so read-time timestamps stay close to arrival. */
    private static final long FAST_POLL_NANOS = TimeUnit.MICROSECONDS.toNanos(250);

    // SDL_EventType values for raw input; their fields are laid out like the gamepad events'
    private static final int EVENT_JOYSTICK_AXIS_MOTION = 0x600, EVENT_JOYSTICK_HAT_MOTION = 0x602,
            EVENT_JOYSTICK_BUTTON_DOWN = 0x603;
    private static final long HAT_INDEX = 20, HAT_VALUE = 21;
    // SDL_EventType values for gamepad input, and offsets into SDL_Event
    private static final int EVENT_GAMEPAD_AXIS_MOTION = 0x650, EVENT_GAMEPAD_BUTTON_DOWN = 0x651,
            EVENT_GAMEPAD_BUTTON_UP = 0x652;
    private static final long EVENT_TIMESTAMP = 8, EVENT_WHICH = 16, BUTTON_INDEX = 20, BUTTON_DOWN = 21;
    /** Button events kept for the UI before the oldest are dropped, if it stops reading them. */
    private static final int MAX_BUTTON_EVENTS = 4096;
    private static final long AXIS_INDEX = 20, AXIS_VALUE = 24;
    /** The same for axis events: about 10 s of a 1000 Hz controller moving one axis. */
    private static final int MAX_AXIS_EVENTS = 1 << 14;
    private static final int EVENT_GAMEPAD_SENSOR_UPDATE = 0x659;
    private static final long SENSOR_TYPE = 20, SENSOR_DATA = 24, SENSOR_TIMESTAMP = 40;
    /** Longest step the orientation is integrated over, so a stall doesn't spin it. */
    private static final double MAX_SENSOR_STEP = 0.1;

    /**
     * A button press or release, as SDL reported it.
     *
     * @param timestamp SDL's event time in nanoseconds; only differences between events are meaningful
     */
    public record ButtonEvent(int id, int button, boolean down, long timestamp) {
    }

    /**
     * A new value for one stick or trigger axis, as SDL reported it.
     *
     * @param value     raw SDL value: sticks -32768..32767, triggers 0..32767
     * @param timestamp SDL's event time in nanoseconds, on the clock of {@link #sdlNanos()}
     */
    public record AxisEvent(int id, int axis, short value, long timestamp) {
    }

    /** Which buttons and triggers a controller has; fixed while it is connected. */
    private record Layout(boolean[] buttons, boolean triggers) {
    }

    /** Per-controller sensor state; poller thread only. */
    private static final class Sensors {
        boolean hasAccel, hasGyro, gotAccel;
        float accelRate, gyroRate;
        final double[] accel = new double[3], gyro = new double[3];
        final Orientation orientation = new Orientation();
        long lastStep;      // sensor timestamp of the last orientation update, 0 for none
        int touchpads;
    }

    /** A device's raw inputs; poller thread only. */
    private static final class Raw {
        final MemorySegment stick;
        final String name;
        final int type, vendor, product;
        final MappingKey key;
        final short[] axes;
        final boolean[] buttons;
        final byte[] hats;
        boolean mapped;         // whether there's a mapping for it in PadLab's file
        RawActivity activity;   // null until SDL has read the device once, so its first values are real

        Raw(Sdl3 sdl, int id, MemorySegment stick) {
            this.stick = stick;
            key = MappingKey.of(sdl.getJoystickGuid(id), sdl.getPlatform());
            name = sdl.getJoystickName(stick);
            type = sdl.getJoystickType(stick);
            vendor = sdl.getJoystickVendor(stick);
            product = sdl.getJoystickProduct(stick);
            axes = new short[sdl.getNumJoystickAxes(stick)];
            buttons = new boolean[sdl.getNumJoystickButtons(stick)];
            hats = new byte[sdl.getNumJoystickHats(stick)];
        }

        void read(Sdl3 sdl) {
            for (int i = 0; i < axes.length; i++) axes[i] = sdl.getJoystickAxis(stick, i);
            for (int i = 0; i < buttons.length; i++) buttons[i] = sdl.getJoystickButton(stick, i);
            for (int i = 0; i < hats.length; i++) hats[i] = sdl.getJoystickHat(stick, i);
        }
    }

    private final Sdl3 sdl;
    private final MappingFile mappings = MappingFile.inSettings();             // poller thread only
    private final Thread thread;
    private final ConcurrentLinkedQueue<Runnable> commands = new ConcurrentLinkedQueue<>();
    private final Map<Integer, MemorySegment> open = new LinkedHashMap<>();   // poller thread only
    private final Map<Integer, int[]> power = new LinkedHashMap<>();          // poller thread only
    private final Map<Integer, Sensors> sensors = new LinkedHashMap<>();      // poller thread only
    private final Map<Integer, Layout> layouts = new LinkedHashMap<>();       // poller thread only
    private final Map<Integer, Raw> raws = new LinkedHashMap<>();             // poller thread only
    private final ConcurrentLinkedQueue<ButtonEvent> buttonEvents = new ConcurrentLinkedQueue<>();
    private final AtomicInteger buttonEventCount = new AtomicInteger();
    private final ConcurrentLinkedQueue<AxisEvent> axisEvents = new ConcurrentLinkedQueue<>();
    private final AtomicInteger axisEventCount = new AtomicInteger();
    private volatile List<GamepadState> snapshot = List.of();
    private volatile List<JoystickState> joysticks = List.of();
    private volatile boolean running = true;

    // Polling-rate measurement; poller thread only
    private int rateId = -1;                       // -1 when no measurement is running
    private long rateEnds;
    private final long[] rateTimes = new long[1 << 16];
    private int rateCount;
    private Consumer<PollingRate> rateDone;

    private GamepadService(Sdl3 sdl) {
        this.sdl = sdl;
        this.thread = Thread.ofPlatform().daemon().name("sdl-gamepad-poller").unstarted(this::run);
    }

    /** Loads SDL3 and starts polling. Throws {@link IllegalStateException} if SDL3 is missing or fails to start. */
    public static GamepadService start() {
        Sdl3 sdl = Sdl3.load();
        GamepadService service = new GamepadService(sdl);
        // SDL must be initialised on the thread that will use it, so wait for the poller to do it.
        Object lock = new Object();
        String[] error = {null};
        boolean[] ready = {false};
        service.commands.add(() -> {
            synchronized (lock) {
                ready[0] = true;
                lock.notifyAll();
            }
        });
        service.initError = msg -> {
            synchronized (lock) {
                error[0] = msg;
                ready[0] = true;
                lock.notifyAll();
            }
        };
        service.thread.start();
        synchronized (lock) {
            while (!ready[0]) {
                try {
                    lock.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while starting SDL3", e);
                }
            }
        }
        if (error[0] != null) {
            throw new IllegalStateException(error[0]);
        }
        return service;
    }

    private Consumer<String> initError = msg -> { };

    public String sdlLocation() {
        return sdl.loadedFrom();
    }

    /** SDL_GetVersion is safe to call from any thread. */
    public String sdlVersion() {
        return sdl.version();
    }

    /** Latest state of every connected controller, in connection order. */
    public List<GamepadState> snapshot() {
        return snapshot;
    }

    /**
     * Latest raw inputs of every connected device, gamepads included, in connection order.
     * A gamepad has the same id here as in {@link #snapshot()}.
     */
    public List<JoystickState> joysticks() {
        return joysticks;
    }

    /** Forgets how far the device's axes went and which of its buttons were pressed. */
    public void resetActivity(int id) {
        commands.add(() -> {
            Raw r = raws.get(id);
            if (r != null && r.activity != null) r.activity.reset(r.axes, r.buttons, r.hats);
        });
    }

    /** Button presses and releases since the last call, oldest first, for every controller. */
    public List<ButtonEvent> takeButtonEvents() {
        List<ButtonEvent> events = new ArrayList<>();
        ButtonEvent e;
        while ((e = buttonEvents.poll()) != null) {
            buttonEventCount.decrementAndGet();
            events.add(e);
        }
        return events;
    }

    /** Stick and trigger changes since the last call, oldest first, for every controller. */
    public List<AxisEvent> takeAxisEvents() {
        List<AxisEvent> events = new ArrayList<>();
        AxisEvent e;
        while ((e = axisEvents.poll()) != null) {
            axisEventCount.decrementAndGet();
            events.add(e);
        }
        return events;
    }

    /** SDL's clock, which event timestamps use: nanoseconds since SDL started. */
    public long sdlNanos() {
        return sdl.ticksNanos();
    }

    /**
     * Rumbles the controller. Strengths are 0..1. {@code onResult} gets null on
     * success or an error message, and is called on the poller thread.
     */
    public void rumble(int id, double low, double high, int durationMs, Consumer<String> onResult) {
        commands.add(() -> {
            MemorySegment pad = open.get(id);
            if (pad == null) {
                onResult.accept("Controller disconnected");
            } else if (sdl.rumbleGamepad(pad, scale(low), scale(high), durationMs)) {
                onResult.accept(null);
            } else {
                onResult.accept(sdl.getError());
            }
        });
    }

    /** Rumbles the trigger motors (Xbox One/Series only). Same contract as {@link #rumble}. */
    public void rumbleTriggers(int id, double left, double right, int durationMs, Consumer<String> onResult) {
        commands.add(() -> {
            MemorySegment pad = open.get(id);
            if (pad == null) {
                onResult.accept("Controller disconnected");
            } else if (sdl.rumbleGamepadTriggers(pad, scale(left), scale(right), durationMs)) {
                onResult.accept(null);
            } else {
                onResult.accept(sdl.getError());
            }
        });
    }

    /**
     * Measures how often the controller sends input reports, from the timestamps of its
     * input events. The sticks must keep moving, because SDL only sends events for changes.
     * {@code onDone} is called on the poller thread with the result, or with null if the
     * controller disconnected. Starting a new measurement replaces one in progress.
     */
    public void measurePollingRate(int id, long durationNanos, Consumer<PollingRate> onDone) {
        commands.add(() -> {
            rateId = id;
            rateEnds = System.nanoTime() + durationNanos;
            rateCount = 0;
            rateDone = onDone;
        });
    }

    /**
     * Maps a device to a gamepad, now and in later runs, along with any others of the same kind.
     * {@code onResult} gets null on success or an error message, and is called on the poller thread.
     *
     * @param extras fields to keep from an earlier mapping, from {@link MappingKey#extras}
     */
    public void saveMapping(int id, Map<MappingTarget, Binding> bindings, String extras, Consumer<String> onResult) {
        commands.add(() -> {
            Raw r = raws.get(id);
            if (r == null) {
                onResult.accept("The device was disconnected.");
                return;
            }
            closeGamepads(r.key);       // reopened below, so its buttons are looked up again
            String line = r.key.line(r.name, bindings, extras, false);
            boolean added = sdl.addGamepadMapping(line);
            if (added && !uses(id, bindings)) {
                line = r.key.line(r.name, bindings, extras, true);
                added = sdl.addGamepadMapping(line);
            }
            String error = null;
            if (!added) {
                error = "SDL didn't accept the mapping: " + sdl.getError();
            } else if (!uses(id, bindings)) {
                error = "SDL uses another mapping instead, probably from the SDL_GAMECONTROLLERCONFIG "
                        + "environment variable, which Steam also sets.";
            } else {
                try {
                    mappings.put(r.key, line);
                } catch (IOException e) {
                    error = "The mapping works until PadLab closes, but couldn't be saved: " + e;
                }
            }
            syncConnected();
            checkMapped();
            onResult.accept(error);
        });
    }

    /** Deletes PadLab's mapping for the device, so SDL's own is used again if it has one. Same contract. */
    public void forgetMapping(int id, Consumer<String> onResult) {
        commands.add(() -> {
            Raw r = raws.get(id);
            if (r == null) {
                onResult.accept("The device was disconnected.");
                return;
            }
            String error = null;
            try {
                mappings.remove(r.key);
                closeGamepads(null);    // SDL frees every mapping
                sdl.reloadGamepadMappings();
                if (mappings.exists()) sdl.addGamepadMappingsFromFile(mappings.path().toString());
            } catch (IOException e) {
                error = "Could not change " + mappings.path() + ": " + e;
            }
            syncConnected();
            checkMapped();
            onResult.accept(error);
        });
    }

    /**
     * Gets the mapping SDL uses for a device, whoever made it, in the format of gamecontrollerdb.txt,
     * or "" if it has none. {@code onResult} is called on the poller thread.
     */
    public void mapping(int id, Consumer<String> onResult) {
        commands.add(() -> {
            String mapping = sdl.getGamepadMapping(id);
            if (!mapping.isEmpty() && !mapping.contains("platform:")) {
                mapping += (mapping.endsWith(",") ? "" : ",") + "platform:" + sdl.getPlatform() + ",";
            }
            onResult.accept(mapping);
        });
    }

    /** Levels the orientation estimate and zeroes its yaw. */
    public void resetOrientation(int id) {
        commands.add(() -> {
            Sensors s = sensors.get(id);
            if (s != null) {
                s.orientation.reset();
                s.lastStep = 0;
            }
        });
    }

    private static int scale(double v) {
        return (int) Math.round(Math.clamp(v, 0, 1) * 65535);
    }

    // ------------------------------------------------------------------ poller thread

    private void run() {
        // Keep reading controllers when the window is not focused.
        sdl.setHint("SDL_JOYSTICK_ALLOW_BACKGROUND_EVENTS", "1");
        if (!sdl.init(Sdl3.INIT_GAMEPAD)) {
            initError.accept("SDL_Init failed: " + sdl.getError());
            return;
        }
        if (mappings.exists() && !sdl.addGamepadMappingsFromFile(mappings.path().toString())) {
            System.err.println("Could not read " + mappings.path() + ": " + sdl.getError());
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment event = arena.allocate(Sdl3.EVENT_SIZE, 8);
            long nextPower = 0;
            long nextFrame = 0;
            while (running) {
                long start = System.nanoTime();

                Runnable cmd;
                while ((cmd = commands.poll()) != null) {
                    cmd.run();
                }

                // Drain the event queue: this pumps SDL's device and input handling.
                // State is read directly below; events only matter for their timestamps.
                while (sdl.pollEvent(event)) {
                    if (rateId >= 0) recordRateEvent(event);
                    int type = event.get(ValueLayout.JAVA_INT, 0);
                    if (type == EVENT_GAMEPAD_SENSOR_UPDATE) sensorEvent(event);
                    else if (type == EVENT_GAMEPAD_BUTTON_DOWN || type == EVENT_GAMEPAD_BUTTON_UP) buttonEvent(event);
                    else if (type == EVENT_GAMEPAD_AXIS_MOTION) axisEvent(event);
                    else if (type >= EVENT_JOYSTICK_AXIS_MOTION && type <= EVENT_JOYSTICK_BUTTON_DOWN) rawEvent(type, event);
                }
                sdl.updateGamepads();

                if (start >= nextFrame) {
                    nextFrame = start + POLL_NANOS;
                    syncConnected();
                    boolean refreshPower = start >= nextPower;
                    if (refreshPower) nextPower = start + POWER_NANOS;
                    snapshot = readAll(refreshPower);
                    joysticks = readRaw();
                }
                if (rateId >= 0) checkRateDone(start);

                long sleep = (rateId >= 0 ? Math.min(nextFrame, start + FAST_POLL_NANOS) : nextFrame)
                        - System.nanoTime();
                if (sleep > 0) {
                    try {
                        TimeUnit.NANOSECONDS.sleep(sleep);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        } finally {
            open.values().forEach(sdl::closeGamepad);
            open.clear();
            raws.values().forEach(r -> sdl.closeJoystick(r.stick));
            raws.clear();
            sdl.quit();
        }
    }

    private void recordRateEvent(MemorySegment event) {
        int type = event.get(ValueLayout.JAVA_INT, 0);
        if (type < EVENT_GAMEPAD_AXIS_MOTION || type > EVENT_GAMEPAD_BUTTON_UP) return;
        if (event.get(ValueLayout.JAVA_INT, EVENT_WHICH) != rateId) return;
        long ts = event.get(ValueLayout.JAVA_LONG, EVENT_TIMESTAMP);
        // Events from one report share a timestamp: count the report once.
        if (rateCount > 0 && rateTimes[rateCount - 1] == ts) return;
        if (rateCount < rateTimes.length) rateTimes[rateCount++] = ts;
    }

    private void buttonEvent(MemorySegment event) {
        int id = event.get(ValueLayout.JAVA_INT, EVENT_WHICH);
        if (!open.containsKey(id)) return;
        if (buttonEventCount.incrementAndGet() > MAX_BUTTON_EVENTS) {
            if (buttonEvents.poll() != null) buttonEventCount.decrementAndGet();
        }
        buttonEvents.add(new ButtonEvent(id,
                Byte.toUnsignedInt(event.get(ValueLayout.JAVA_BYTE, BUTTON_INDEX)),
                event.get(ValueLayout.JAVA_BOOLEAN, BUTTON_DOWN),
                event.get(ValueLayout.JAVA_LONG, EVENT_TIMESTAMP)));
    }

    private void axisEvent(MemorySegment event) {
        int id = event.get(ValueLayout.JAVA_INT, EVENT_WHICH);
        if (!open.containsKey(id)) return;
        if (axisEventCount.incrementAndGet() > MAX_AXIS_EVENTS) {
            if (axisEvents.poll() != null) axisEventCount.decrementAndGet();
        }
        axisEvents.add(new AxisEvent(id,
                Byte.toUnsignedInt(event.get(ValueLayout.JAVA_BYTE, AXIS_INDEX)),
                event.get(ValueLayout.JAVA_SHORT, AXIS_VALUE),
                event.get(ValueLayout.JAVA_LONG, EVENT_TIMESTAMP)));
    }

    private void rawEvent(int type, MemorySegment event) {
        Raw r = raws.get(event.get(ValueLayout.JAVA_INT, EVENT_WHICH));
        if (r == null || r.activity == null) return;
        if (type == EVENT_JOYSTICK_AXIS_MOTION) {
            r.activity.axis(Byte.toUnsignedInt(event.get(ValueLayout.JAVA_BYTE, AXIS_INDEX)),
                    event.get(ValueLayout.JAVA_SHORT, AXIS_VALUE));
        } else if (type == EVENT_JOYSTICK_HAT_MOTION) {
            r.activity.hat(Byte.toUnsignedInt(event.get(ValueLayout.JAVA_BYTE, HAT_INDEX)),
                    event.get(ValueLayout.JAVA_BYTE, HAT_VALUE));
        } else if (type == EVENT_JOYSTICK_BUTTON_DOWN) {
            r.activity.button(Byte.toUnsignedInt(event.get(ValueLayout.JAVA_BYTE, BUTTON_INDEX)));
        }
    }

    private void sensorEvent(MemorySegment event) {
        Sensors s = sensors.get(event.get(ValueLayout.JAVA_INT, EVENT_WHICH));
        if (s == null) return;
        int type = event.get(ValueLayout.JAVA_INT, SENSOR_TYPE);
        long ts = event.get(ValueLayout.JAVA_LONG, SENSOR_TIMESTAMP);
        if (ts == 0) ts = event.get(ValueLayout.JAVA_LONG, EVENT_TIMESTAMP);
        double[] target = type == Sdl3.SENSOR_ACCEL ? s.accel : type == Sdl3.SENSOR_GYRO ? s.gyro : null;
        if (target == null) return;
        for (int i = 0; i < 3; i++) {
            target[i] = event.get(ValueLayout.JAVA_FLOAT, SENSOR_DATA + 4L * i);
        }
        if (type == Sdl3.SENSOR_ACCEL) s.gotAccel = true;

        // Step the orientation on gyroscope readings, or on accelerometer ones if there is no gyroscope.
        boolean step = type == Sdl3.SENSOR_GYRO || !s.hasGyro;
        if (!step) return;
        if (s.lastStep != 0 && ts > s.lastStep) {
            double dt = Math.min(MAX_SENSOR_STEP, (ts - s.lastStep) / 1e9);
            double[] rates = s.hasGyro ? s.gyro : new double[3];
            s.orientation.update(rates, s.hasAccel && s.gotAccel ? s.accel : null, dt);
        }
        s.lastStep = ts;
    }

    private void checkRateDone(long now) {
        boolean gone = !open.containsKey(rateId);
        if (!gone && now < rateEnds) return;
        Consumer<PollingRate> done = rateDone;
        PollingRate result = gone ? null : PollingRate.from(rateTimes, rateCount);
        rateId = -1;
        rateDone = null;
        done.accept(result);
    }

    /** Whether SDL maps the device this way. */
    private boolean uses(int id, Map<MappingTarget, Binding> bindings) {
        return sdl.getGamepadMapping(id).contains("," + MappingKey.bindings(bindings));
    }

    private boolean inFile(MappingKey key) {
        try {
            return mappings.contains(key);
        } catch (IOException e) {
            return false;
        }
    }

    private void checkMapped() {
        raws.values().forEach(r -> r.mapped = inFile(r.key));
    }

    /** Closes the open gamepads of one kind, or all of them if it's null. {@link #syncConnected} opens them again. */
    private void closeGamepads(MappingKey key) {
        open.entrySet().removeIf(e -> {
            Raw r = raws.get(e.getKey());
            if (key != null && (r == null || !r.key.equals(key))) return false;
            closed(e.getKey(), e.getValue());
            return true;
        });
    }

    private void closed(int id, MemorySegment pad) {
        sdl.closeGamepad(pad);
        power.remove(id);
        sensors.remove(id);
        layouts.remove(id);
    }

    private void syncConnected() {
        int[] ids = sdl.getGamepads();
        Set<Integer> present = new HashSet<>();
        for (int id : ids) {
            present.add(id);
            if (!open.containsKey(id)) {
                MemorySegment pad = sdl.openGamepad(id);
                if (!pad.equals(MemorySegment.NULL)) {
                    open.put(id, pad);
                    sensors.put(id, setUpSensors(pad));
                    layouts.put(id, layout(pad));
                }
            }
        }
        open.entrySet().removeIf(e -> {
            if (!present.contains(e.getKey()) || !sdl.gamepadConnected(e.getValue())) {
                closed(e.getKey(), e.getValue());
                return true;
            }
            return false;
        });
    }

    /** Reads the raw inputs of every device, gamepads too, opening new ones and closing those that are gone. */
    private List<JoystickState> readRaw() {
        Set<Integer> present = new LinkedHashSet<>();
        for (int id : sdl.getJoysticks()) present.add(id);
        raws.entrySet().removeIf(e -> {
            MemorySegment stick = e.getValue().stick;
            if (present.contains(e.getKey()) && sdl.joystickConnected(stick)) return false;
            sdl.closeJoystick(stick);
            return true;
        });
        List<JoystickState> states = new ArrayList<>(raws.size());
        for (var e : raws.entrySet()) {
            Raw r = e.getValue();
            r.read(sdl);
            if (r.activity == null) r.activity = new RawActivity(r.axes, r.buttons.length, r.hats.length);
            RawActivity a = r.activity;
            states.add(new JoystickState(e.getKey(), open.containsKey(e.getKey()), r.name, r.type, r.vendor, r.product,
                    r.axes.clone(), a.min(), a.max(), r.buttons.clone(), a.pressed(), r.hats.clone(), a.directions(),
                    r.key, r.mapped));
        }
        // New devices are first read next time, once SDL has polled them
        for (int id : present) {
            if (raws.containsKey(id)) continue;
            MemorySegment stick = sdl.openJoystick(id);
            if (stick.equals(MemorySegment.NULL)) continue;
            Raw r = new Raw(sdl, id, stick);
            r.mapped = inFile(r.key);
            raws.put(id, r);
        }
        return List.copyOf(states);
    }

    private Layout layout(MemorySegment pad) {
        boolean[] buttons = new boolean[GamepadState.BUTTON_COUNT];
        for (int b = 0; b < buttons.length; b++) buttons[b] = sdl.gamepadHasButton(pad, b);
        return new Layout(buttons, sdl.gamepadHasAxis(pad, GamepadState.LEFT_TRIGGER)
                && sdl.gamepadHasAxis(pad, GamepadState.RIGHT_TRIGGER));
    }

    /** Turns on the accelerometer and gyroscope, if the controller has them. */
    private Sensors setUpSensors(MemorySegment pad) {
        Sensors s = new Sensors();
        if (sdl.gamepadHasSensor(pad, Sdl3.SENSOR_ACCEL) && sdl.setGamepadSensorEnabled(pad, Sdl3.SENSOR_ACCEL, true)) {
            s.hasAccel = true;
            s.accelRate = sdl.getGamepadSensorDataRate(pad, Sdl3.SENSOR_ACCEL);
        }
        if (sdl.gamepadHasSensor(pad, Sdl3.SENSOR_GYRO) && sdl.setGamepadSensorEnabled(pad, Sdl3.SENSOR_GYRO, true)) {
            s.hasGyro = true;
            s.gyroRate = sdl.getGamepadSensorDataRate(pad, Sdl3.SENSOR_GYRO);
        }
        s.touchpads = sdl.getNumGamepadTouchpads(pad);
        return s;
    }

    private static GamepadState.Motion motion(Sensors s) {
        if (!s.hasAccel && !s.hasGyro) return null;
        Orientation o = s.orientation;
        return new GamepadState.Motion(s.hasAccel, s.hasGyro, s.accelRate, s.gyroRate,
                s.accel.clone(), s.gyro.clone(), o.quaternion(),
                o.pitchDegrees(), o.rollDegrees(), o.yawDegrees());
    }

    /** Fingers on the first touchpad. */
    private GamepadState.Finger[] fingers(MemorySegment pad, Sensors s) {
        if (s.touchpads == 0) return new GamepadState.Finger[0];
        int n = Math.max(0, sdl.getNumGamepadTouchpadFingers(pad, 0));
        GamepadState.Finger[] fingers = new GamepadState.Finger[n];
        for (int i = 0; i < n; i++) {
            float[] f = sdl.getGamepadTouchpadFinger(pad, 0, i);
            fingers[i] = f == null ? new GamepadState.Finger(false, 0, 0, 0)
                    : new GamepadState.Finger(f[0] != 0, f[1], f[2], f[3]);
        }
        return fingers;
    }

    private List<GamepadState> readAll(boolean refreshPower) {
        List<GamepadState> states = new ArrayList<>(open.size());
        for (var e : open.entrySet()) {
            int id = e.getKey();
            MemorySegment pad = e.getValue();
            short[] axes = new short[GamepadState.AXIS_COUNT];
            for (int a = 0; a < axes.length; a++) {
                axes[a] = sdl.getGamepadAxis(pad, a);
            }
            boolean[] buttons = new boolean[GamepadState.BUTTON_COUNT];
            for (int b = 0; b < buttons.length; b++) {
                buttons[b] = sdl.getGamepadButton(pad, b);
            }
            int[] pw = refreshPower || !power.containsKey(id)
                    ? power.compute(id, (k, v) -> sdl.getGamepadPowerInfo(pad))
                    : power.get(id);
            Sensors s = sensors.get(id);
            Layout layout = layouts.get(id);
            states.add(new GamepadState(id, sdl.getGamepadName(pad), sdl.getGamepadTypeName(pad),
                    sdl.getGamepadVendor(pad), sdl.getGamepadProduct(pad), axes, buttons, layout.buttons(), layout.triggers(), pw[0], pw[1],
                    motion(s), s.touchpads, fingers(pad, s)));
        }
        return List.copyOf(states);
    }

    @Override
    public void close() {
        running = false;
        thread.interrupt();
        try {
            thread.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
