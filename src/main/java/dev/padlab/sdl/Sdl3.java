package dev.padlab.sdl;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BOOLEAN;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/**
 * Hand-written FFM bindings for the small part of SDL3 this app needs.
 * <p>
 * Not thread-safe: SDL's gamepad API should be used from one thread, so only
 * {@link dev.padlab.GamepadService}'s poller thread calls into this class.
 * <p>
 * Every downcall shape used here must also be listed in
 * {@code META-INF/native-image/dev.padlab/padlab/reachability-metadata.json}
 * for the GraalVM native image.
 */
public final class Sdl3 {

    public static final int INIT_GAMEPAD = 0x0000_2000;

    /** SDL_SensorType values PadLab reads. */
    public static final int SENSOR_ACCEL = 1, SENSOR_GYRO = 2;

    /** SDL_Event is a 128-byte union; the first field is the Uint32 event type. */
    public static final long EVENT_SIZE = 128;

    /** SDL_GUID, which SDL passes by value: 16 bytes. */
    private static final MemoryLayout GUID = MemoryLayout.structLayout(MemoryLayout.sequenceLayout(16, JAVA_BYTE));

    private static final Linker LINKER = Linker.nativeLinker();

    private final String loadedFrom;
    private final MethodHandle init, quit, getError, setHint, free, pollEvent, getVersion, getTicksNS;
    private final MethodHandle getGamepads, openGamepad, closeGamepad, gamepadConnected, updateGamepads;
    private final MethodHandle getGamepadId, getGamepadName, getGamepadType, getGamepadStringForType;
    private final MethodHandle getGamepadVendor, getGamepadProduct, getGamepadPowerInfo;
    private final MethodHandle getGamepadAxis, getGamepadButton, gamepadHasButton, gamepadHasAxis, rumbleGamepad, rumbleGamepadTriggers;
    private final MethodHandle gamepadHasSensor, setGamepadSensorEnabled, getGamepadSensorDataRate;
    private final MethodHandle getNumGamepadTouchpads, getNumGamepadTouchpadFingers, getGamepadTouchpadFinger;
    private final MethodHandle getJoysticks, openJoystick, closeJoystick, joystickConnected;
    private final MethodHandle getJoystickName, getJoystickType, getJoystickVendor, getJoystickProduct;
    private final MethodHandle getNumJoystickAxes, getNumJoystickButtons, getNumJoystickHats;
    private final MethodHandle getJoystickAxis, getJoystickButton, getJoystickHat;
    private final MethodHandle getPlatform, getJoystickGuidForId, getGamepadMappingForId;
    private final MethodHandle addGamepadMapping, addGamepadMappingsFromFile, reloadGamepadMappings;

    private Sdl3(SymbolLookup lib, String loadedFrom) {
        this.loadedFrom = loadedFrom;
        init = fn(lib, "SDL_Init", FunctionDescriptor.of(JAVA_BOOLEAN, JAVA_INT));
        quit = fn(lib, "SDL_Quit", FunctionDescriptor.ofVoid());
        getError = fn(lib, "SDL_GetError", FunctionDescriptor.of(ADDRESS));
        setHint = fn(lib, "SDL_SetHint", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
        free = fn(lib, "SDL_free", FunctionDescriptor.ofVoid(ADDRESS));
        pollEvent = fn(lib, "SDL_PollEvent", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
        getVersion = fn(lib, "SDL_GetVersion", FunctionDescriptor.of(JAVA_INT));
        getTicksNS = fn(lib, "SDL_GetTicksNS", FunctionDescriptor.of(JAVA_LONG));

        getGamepads = fn(lib, "SDL_GetGamepads", FunctionDescriptor.of(ADDRESS, ADDRESS));
        openGamepad = fn(lib, "SDL_OpenGamepad", FunctionDescriptor.of(ADDRESS, JAVA_INT));
        closeGamepad = fn(lib, "SDL_CloseGamepad", FunctionDescriptor.ofVoid(ADDRESS));
        gamepadConnected = fn(lib, "SDL_GamepadConnected", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
        updateGamepads = fn(lib, "SDL_UpdateGamepads", FunctionDescriptor.ofVoid());

        getGamepadId = fn(lib, "SDL_GetGamepadID", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getGamepadName = fn(lib, "SDL_GetGamepadName", FunctionDescriptor.of(ADDRESS, ADDRESS));
        getGamepadType = fn(lib, "SDL_GetGamepadType", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getGamepadStringForType = fn(lib, "SDL_GetGamepadStringForType", FunctionDescriptor.of(ADDRESS, JAVA_INT));
        getGamepadVendor = fn(lib, "SDL_GetGamepadVendor", FunctionDescriptor.of(JAVA_SHORT, ADDRESS));
        getGamepadProduct = fn(lib, "SDL_GetGamepadProduct", FunctionDescriptor.of(JAVA_SHORT, ADDRESS));
        getGamepadPowerInfo = fn(lib, "SDL_GetGamepadPowerInfo", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));

        getGamepadAxis = fn(lib, "SDL_GetGamepadAxis", FunctionDescriptor.of(JAVA_SHORT, ADDRESS, JAVA_INT));
        getGamepadButton = fn(lib, "SDL_GetGamepadButton", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
        gamepadHasButton = fn(lib, "SDL_GamepadHasButton", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
        gamepadHasAxis = fn(lib, "SDL_GamepadHasAxis", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
        rumbleGamepad = fn(lib, "SDL_RumbleGamepad",
                FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_SHORT, JAVA_SHORT, JAVA_INT));
        rumbleGamepadTriggers = fn(lib, "SDL_RumbleGamepadTriggers",
                FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_SHORT, JAVA_SHORT, JAVA_INT));

        gamepadHasSensor = fn(lib, "SDL_GamepadHasSensor", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
        setGamepadSensorEnabled = fn(lib, "SDL_SetGamepadSensorEnabled",
                FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT, JAVA_BOOLEAN));
        getGamepadSensorDataRate = fn(lib, "SDL_GetGamepadSensorDataRate",
                FunctionDescriptor.of(JAVA_FLOAT, ADDRESS, JAVA_INT));
        getNumGamepadTouchpads = fn(lib, "SDL_GetNumGamepadTouchpads", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getNumGamepadTouchpadFingers = fn(lib, "SDL_GetNumGamepadTouchpadFingers",
                FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
        getGamepadTouchpadFinger = fn(lib, "SDL_GetGamepadTouchpadFinger",
                FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS));

        getJoysticks = fn(lib, "SDL_GetJoysticks", FunctionDescriptor.of(ADDRESS, ADDRESS));
        openJoystick = fn(lib, "SDL_OpenJoystick", FunctionDescriptor.of(ADDRESS, JAVA_INT));
        closeJoystick = fn(lib, "SDL_CloseJoystick", FunctionDescriptor.ofVoid(ADDRESS));
        joystickConnected = fn(lib, "SDL_JoystickConnected", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
        getJoystickName = fn(lib, "SDL_GetJoystickName", FunctionDescriptor.of(ADDRESS, ADDRESS));
        getJoystickType = fn(lib, "SDL_GetJoystickType", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getJoystickVendor = fn(lib, "SDL_GetJoystickVendor", FunctionDescriptor.of(JAVA_SHORT, ADDRESS));
        getJoystickProduct = fn(lib, "SDL_GetJoystickProduct", FunctionDescriptor.of(JAVA_SHORT, ADDRESS));
        getNumJoystickAxes = fn(lib, "SDL_GetNumJoystickAxes", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getNumJoystickButtons = fn(lib, "SDL_GetNumJoystickButtons", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getNumJoystickHats = fn(lib, "SDL_GetNumJoystickHats", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getJoystickAxis = fn(lib, "SDL_GetJoystickAxis", FunctionDescriptor.of(JAVA_SHORT, ADDRESS, JAVA_INT));
        getJoystickButton = fn(lib, "SDL_GetJoystickButton", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
        getJoystickHat = fn(lib, "SDL_GetJoystickHat", FunctionDescriptor.of(JAVA_BYTE, ADDRESS, JAVA_INT));

        getPlatform = fn(lib, "SDL_GetPlatform", FunctionDescriptor.of(ADDRESS));
        getJoystickGuidForId = fn(lib, "SDL_GetJoystickGUIDForID", FunctionDescriptor.of(GUID, JAVA_INT));
        getGamepadMappingForId = fn(lib, "SDL_GetGamepadMappingForID", FunctionDescriptor.of(ADDRESS, JAVA_INT));
        addGamepadMapping = fn(lib, "SDL_AddGamepadMapping", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        addGamepadMappingsFromFile = fn(lib, "SDL_AddGamepadMappingsFromFile", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        reloadGamepadMappings = fn(lib, "SDL_ReloadGamepadMappings", FunctionDescriptor.of(JAVA_BOOLEAN));
    }

    // ------------------------------------------------------------------ loading

    /** Shown in the About window when SDL3 is linked into the executable. */
    public static final String BUILT_IN = "built into the app";

    /**
     * Finds and loads SDL3. Order: the {@code padlab.sdl3} system property, SDL3
     * statically linked into this executable (native builds), a copy next to the
     * executable, then the platform's usual library names.
     */
    public static Sdl3 load() {
        List<String> candidates = new ArrayList<>();
        String override = System.getProperty("padlab.sdl3");
        if (override != null && !override.isBlank()) {
            candidates.add(override);
        } else if (SdlLinkage.STATIC) {
            // Native build with SDL3 linked in: no library to load.
            return new Sdl3(BuiltInSdl.lookup(), BUILT_IN);
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        List<String> names;
        if (os.contains("win")) {
            names = List.of("SDL3.dll");
        } else if (os.contains("mac")) {
            names = List.of("libSDL3.0.dylib", "libSDL3.dylib",
                    "/opt/homebrew/lib/libSDL3.dylib", "/usr/local/lib/libSDL3.dylib");
        } else {
            names = List.of("libSDL3.so.0", "libSDL3.so");
        }
        Path exeDir = ProcessHandle.current().info().command()
                .map(Path::of).map(Path::getParent).orElse(null);
        if (exeDir != null) {
            for (String n : names) {
                Path p = exeDir.resolve(Path.of(n).getFileName());
                if (Files.isRegularFile(p)) candidates.add(p.toString());
            }
        }
        candidates.addAll(names);

        StringBuilder tried = new StringBuilder();
        for (String c : candidates) {
            try {
                SymbolLookup lib = SymbolLookup.libraryLookup(c, Arena.global());
                return new Sdl3(lib, c);
            } catch (IllegalArgumentException | IllegalStateException e) {
                tried.append("\n  ").append(c).append(": ").append(e.getMessage());
            }
        }
        throw new IllegalStateException("Could not load SDL3. Tried:" + tried);
    }

    private static MethodHandle fn(SymbolLookup lib, String name, FunctionDescriptor desc) {
        MemorySegment addr = lib.find(name)
                .orElseThrow(() -> new IllegalStateException("SDL3 symbol not found: " + name));
        return LINKER.downcallHandle(addr, desc);
    }

    public String loadedFrom() {
        return loadedFrom;
    }

    /** The SDL version actually running, e.g. "3.4.22". */
    public String version() {
        try {
            int v = (int) getVersion.invokeExact();
            return (v / 1_000_000) + "." + (v / 1_000 % 1_000) + "." + (v % 1_000);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Nanoseconds since SDL started, the clock event timestamps use. Safe from any thread. */
    public long ticksNanos() {
        try {
            return (long) getTicksNS.invokeExact();
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    // ------------------------------------------------------------------ core

    public boolean init(int flags) {
        try {
            return (boolean) init.invokeExact(flags);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public void quit() {
        try {
            quit.invokeExact();
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public String getError() {
        try {
            return cString((MemorySegment) getError.invokeExact());
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public boolean setHint(String name, String value) {
        try (Arena arena = Arena.ofConfined()) {
            return (boolean) setHint.invokeExact(arena.allocateFrom(name), arena.allocateFrom(value));
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Fills {@code event} (at least {@link #EVENT_SIZE} bytes) and returns true if an event was pending. */
    public boolean pollEvent(MemorySegment event) {
        try {
            return (boolean) pollEvent.invokeExact(event);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    // ------------------------------------------------------------------ gamepads

    /** Instance ids of the gamepads currently connected. */
    public int[] getGamepads() {
        return ids(getGamepads);
    }

    /** Calls a function that returns an SDL_malloc'ed array of ids and sets its length. */
    private int[] ids(MethodHandle function) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment count = arena.allocate(JAVA_INT);
            MemorySegment ids = (MemorySegment) function.invokeExact(count);
            if (ids.equals(MemorySegment.NULL)) {
                return new int[0];
            }
            int n = count.get(JAVA_INT, 0);
            int[] result = ids.reinterpret(MemoryLayout.sequenceLayout(n, JAVA_INT).byteSize())
                    .toArray(JAVA_INT);
            free.invokeExact(ids);
            return result;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Returns the SDL_Gamepad pointer, or {@link MemorySegment#NULL} on failure. */
    public MemorySegment openGamepad(int instanceId) {
        try {
            return (MemorySegment) openGamepad.invokeExact(instanceId);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public void closeGamepad(MemorySegment pad) {
        try {
            closeGamepad.invokeExact(pad);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public boolean gamepadConnected(MemorySegment pad) {
        try {
            return (boolean) gamepadConnected.invokeExact(pad);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public void updateGamepads() {
        try {
            updateGamepads.invokeExact();
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public int getGamepadId(MemorySegment pad) {
        try {
            return (int) getGamepadId.invokeExact(pad);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public String getGamepadName(MemorySegment pad) {
        try {
            String name = cString((MemorySegment) getGamepadName.invokeExact(pad));
            return name.isEmpty() ? "Unknown controller" : name;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** SDL's short type name, e.g. "xbox360", "xboxone", "ps4", "ps5", "switchpro", or "" if unknown. */
    public String getGamepadTypeName(MemorySegment pad) {
        try {
            int type = (int) getGamepadType.invokeExact(pad);
            return cString((MemorySegment) getGamepadStringForType.invokeExact(type));
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public int getGamepadVendor(MemorySegment pad) {
        try {
            return ((short) getGamepadVendor.invokeExact(pad)) & 0xFFFF;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public int getGamepadProduct(MemorySegment pad) {
        try {
            return ((short) getGamepadProduct.invokeExact(pad)) & 0xFFFF;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Returns {state, percent}; state is an SDL_PowerState, percent is -1 when unknown. */
    public int[] getGamepadPowerInfo(MemorySegment pad) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment percent = arena.allocate(JAVA_INT);
            int state = (int) getGamepadPowerInfo.invokeExact(pad, percent);
            return new int[]{state, percent.get(JAVA_INT, 0)};
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Raw axis value: sticks are -32768..32767, triggers 0..32767. */
    public short getGamepadAxis(MemorySegment pad, int axis) {
        try {
            return (short) getGamepadAxis.invokeExact(pad, axis);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public boolean getGamepadButton(MemorySegment pad, int button) {
        try {
            return (boolean) getGamepadButton.invokeExact(pad, button);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Whether the controller's mapping includes this button. */
    public boolean gamepadHasButton(MemorySegment pad, int button) {
        try {
            return (boolean) gamepadHasButton.invokeExact(pad, button);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Whether the controller's mapping includes this axis. */
    public boolean gamepadHasAxis(MemorySegment pad, int axis) {
        try {
            return (boolean) gamepadHasAxis.invokeExact(pad, axis);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Strengths are 0..65535. Returns false if the controller has no rumble. */
    public boolean rumbleGamepad(MemorySegment pad, int low, int high, int durationMs) {
        try {
            return (boolean) rumbleGamepad.invokeExact(pad, (short) low, (short) high, durationMs);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Trigger motors (Xbox One/Series "impulse triggers"). Strengths are 0..65535. */
    public boolean rumbleGamepadTriggers(MemorySegment pad, int left, int right, int durationMs) {
        try {
            return (boolean) rumbleGamepadTriggers.invokeExact(pad, (short) left, (short) right, durationMs);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public boolean gamepadHasSensor(MemorySegment pad, int sensorType) {
        try {
            return (boolean) gamepadHasSensor.invokeExact(pad, sensorType);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Sensors are off until enabled; SDL then sends SDL_EVENT_GAMEPAD_SENSOR_UPDATE events. */
    public boolean setGamepadSensorEnabled(MemorySegment pad, int sensorType, boolean enabled) {
        try {
            return (boolean) setGamepadSensorEnabled.invokeExact(pad, sensorType, enabled);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Reports per second the sensor sends, or 0 if unknown. */
    public float getGamepadSensorDataRate(MemorySegment pad, int sensorType) {
        try {
            return (float) getGamepadSensorDataRate.invokeExact(pad, sensorType);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public int getNumGamepadTouchpads(MemorySegment pad) {
        try {
            return (int) getNumGamepadTouchpads.invokeExact(pad);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public int getNumGamepadTouchpadFingers(MemorySegment pad, int touchpad) {
        try {
            return (int) getNumGamepadTouchpadFingers.invokeExact(pad, touchpad);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /**
     * Returns {down, x, y, pressure} with down as 1 or 0, x and y in 0..1 from the
     * top-left corner, and pressure in 0..1; or null if the finger can't be read.
     */
    public float[] getGamepadTouchpadFinger(MemorySegment pad, int touchpad, int finger) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment down = arena.allocate(JAVA_BOOLEAN);
            MemorySegment xyp = arena.allocate(JAVA_FLOAT, 3);
            boolean ok = (boolean) getGamepadTouchpadFinger.invokeExact(pad, touchpad, finger, down,
                    xyp, xyp.asSlice(4), xyp.asSlice(8));
            if (!ok) return null;
            return new float[]{down.get(JAVA_BOOLEAN, 0) ? 1 : 0,
                    xyp.get(JAVA_FLOAT, 0), xyp.get(JAVA_FLOAT, 4), xyp.get(JAVA_FLOAT, 8)};
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    // ------------------------------------------------------------------ joysticks (raw inputs)

    /** Instance ids of every connected device, gamepads included. A gamepad has the same id here. */
    public int[] getJoysticks() {
        return ids(getJoysticks);
    }

    /**
     * Returns the SDL_Joystick pointer, or {@link MemorySegment#NULL} on failure. A device that is
     * also open as a gamepad can be opened too; each needs its own close.
     */
    public MemorySegment openJoystick(int instanceId) {
        try {
            return (MemorySegment) openJoystick.invokeExact(instanceId);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public void closeJoystick(MemorySegment stick) {
        try {
            closeJoystick.invokeExact(stick);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public boolean joystickConnected(MemorySegment stick) {
        try {
            return (boolean) joystickConnected.invokeExact(stick);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public String getJoystickName(MemorySegment stick) {
        try {
            String name = cString((MemorySegment) getJoystickName.invokeExact(stick));
            return name.isEmpty() ? "Unknown device" : name;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** An SDL_JoystickType. */
    public int getJoystickType(MemorySegment stick) {
        return count(getJoystickType, stick);
    }

    public int getJoystickVendor(MemorySegment stick) {
        try {
            return ((short) getJoystickVendor.invokeExact(stick)) & 0xFFFF;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public int getJoystickProduct(MemorySegment stick) {
        try {
            return ((short) getJoystickProduct.invokeExact(stick)) & 0xFFFF;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public int getNumJoystickAxes(MemorySegment stick) {
        return count(getNumJoystickAxes, stick);
    }

    public int getNumJoystickButtons(MemorySegment stick) {
        return count(getNumJoystickButtons, stick);
    }

    public int getNumJoystickHats(MemorySegment stick) {
        return count(getNumJoystickHats, stick);
    }

    /** Calls a function that takes the device and returns an int; failures (-1) become 0. */
    private static int count(MethodHandle function, MemorySegment stick) {
        try {
            return Math.max(0, (int) function.invokeExact(stick));
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Raw axis value, -32768..32767, whatever the axis is. */
    public short getJoystickAxis(MemorySegment stick, int axis) {
        try {
            return (short) getJoystickAxis.invokeExact(stick, axis);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    public boolean getJoystickButton(MemorySegment stick, int button) {
        try {
            return (boolean) getJoystickButton.invokeExact(stick, button);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** SDL_HAT_* bits: 1 up, 2 right, 4 down, 8 left, 0 centred. */
    public byte getJoystickHat(MemorySegment stick, int hat) {
        try {
            return (byte) getJoystickHat.invokeExact(stick, hat);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    // ------------------------------------------------------------------ gamepad mappings

    /** What SDL calls this system in a mapping's platform field: "Linux", "macOS" or "Windows". */
    public String getPlatform() {
        try {
            return cString((MemorySegment) getPlatform.invokeExact());
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** The 16 bytes that identify the kind of device to a mapping; all zero if the id is unknown. */
    public byte[] getJoystickGuid(int instanceId) {
        try (Arena arena = Arena.ofConfined()) {
            // A struct returned by value: the linker wants an allocator to put it in
            MemorySegment guid = (MemorySegment) getJoystickGuidForId.invokeExact((SegmentAllocator) arena, instanceId);
            return guid.toArray(JAVA_BYTE);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** The mapping SDL uses for the device, whoever made it, or "" if it has none. */
    public String getGamepadMapping(int instanceId) {
        try {
            MemorySegment text = (MemorySegment) getGamepadMappingForId.invokeExact(instanceId);
            String mapping = cString(text);
            free.invokeExact(text);
            return mapping;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Adds a mapping, or replaces the one for the same kind of device. Returns false if SDL can't read it. */
    public boolean addGamepadMapping(String mapping) {
        try (Arena arena = Arena.ofConfined()) {
            return (int) addGamepadMapping.invokeExact(arena.allocateFrom(mapping)) >= 0;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** Adds the mappings in a file that are for this platform, one per line. Returns false if it can't be read. */
    public boolean addGamepadMappingsFromFile(String path) {
        try (Arena arena = Arena.ofConfined()) {
            return (int) addGamepadMappingsFromFile.invokeExact(arena.allocateFrom(path)) >= 0;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /**
     * Drops every mapping that was added and goes back to SDL's own. Close all gamepads first:
     * SDL frees the mappings that open ones point to.
     */
    public boolean reloadGamepadMappings() {
        try {
            return (boolean) reloadGamepadMappings.invokeExact();
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String cString(MemorySegment ptr) {
        if (ptr.equals(MemorySegment.NULL)) {
            return "";
        }
        return ptr.reinterpret(Long.MAX_VALUE).getString(0);
    }

    private static RuntimeException rethrow(Throwable t) {
        if (t instanceof RuntimeException re) return re;
        if (t instanceof Error e) throw e;
        return new RuntimeException(t);
    }
}
