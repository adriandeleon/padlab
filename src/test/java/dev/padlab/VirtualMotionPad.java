package dev.padlab;

import javafx.application.Application;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BOOLEAN;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/**
 * Manual test, not shipped: starts PadLab on the JVM and attaches an SDL virtual
 * controller with an accelerometer, a gyroscope and a two-finger touchpad, for
 * checking the Motion and Touchpad views without such a controller.
 *
 * <p>The controller follows a known path: level for 2 s, then 30° nose up, 20° of roll
 * and 45° of yaw, 2 s each, then it holds still. Its true angles are printed twice a
 * second, to compare with PadLab's. Finger 1 circles the touchpad; finger 2 rests at
 * (0.80, 0.30) with half pressure.
 *
 * <p>Needs SDL 3.4 or later: SDL 3.2.10's virtual-joystick sensor queue never records
 * its new size when it grows, so queued sensor readings overrun the heap and crash the
 * process. Point both PadLab and this launcher at a newer build with -Dpadlab.sdl3:
 * {@code java -Dpadlab.sdl3=/path/to/libSDL3.so.0 -cp target/classes:target/test-classes:<dependencies> dev.padlab.VirtualMotionPad}
 * <p>{@code -Dvmp.noSensors=true} and {@code -Dvmp.noTouch=true} leave out the sensor
 * readings or the touchpad.
 */
public final class VirtualMotionPad {

    private static final Linker LINKER = Linker.nativeLinker();
    private static final double RATE = 250;
    private static final boolean SEND_SENSORS = !Boolean.getBoolean("vmp.noSensors");
    private static final boolean SEND_TOUCH = !Boolean.getBoolean("vmp.noTouch");

    public static void main(String[] args) {
        Thread.ofPlatform().daemon().name("virtual-motion-pad").start(VirtualMotionPad::run);
        Application.launch(PadLabApp.class, args);
    }

    private static void run() {
        try {
            simulate();
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static void simulate() throws Throwable {
        // The same library PadLab loads: -Dpadlab.sdl3=/path/to/libSDL3.so.0, else the system one
        SymbolLookup lib = SymbolLookup.libraryLookup(System.getProperty("padlab.sdl3", "libSDL3.so.0"), Arena.global());
        MethodHandle wasInit = fn(lib, "SDL_WasInit", FunctionDescriptor.of(JAVA_INT, JAVA_INT));
        MethodHandle attach = fn(lib, "SDL_AttachVirtualJoystick", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        MethodHandle openJoystick = fn(lib, "SDL_OpenJoystick", FunctionDescriptor.of(ADDRESS, JAVA_INT));
        MethodHandle setTouchpad = fn(lib, "SDL_SetJoystickVirtualTouchpad", FunctionDescriptor.of(JAVA_BOOLEAN,
                ADDRESS, JAVA_INT, JAVA_INT, JAVA_BOOLEAN, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT));
        MethodHandle sendSensor = fn(lib, "SDL_SendJoystickVirtualSensorData", FunctionDescriptor.of(JAVA_BOOLEAN,
                ADDRESS, JAVA_INT, JAVA_LONG, ADDRESS, JAVA_INT));
        MethodHandle getError = fn(lib, "SDL_GetError", FunctionDescriptor.of(ADDRESS));

        while ((int) wasInit.invokeExact(0x2000) == 0) Thread.sleep(100);   // SDL_INIT_GAMEPAD
        Thread.sleep(500);

        Arena arena = Arena.global();
        MemorySegment touchpads = arena.allocate(8);
        touchpads.set(JAVA_SHORT, 0, (short) 2);                  // nfingers
        MemorySegment sensors = arena.allocate(16);
        sensors.set(JAVA_INT, 0, 1);                               // SDL_SENSOR_ACCEL
        sensors.set(JAVA_FLOAT, 4, (float) RATE);
        sensors.set(JAVA_INT, 8, 2);                               // SDL_SENSOR_GYRO
        sensors.set(JAVA_FLOAT, 12, (float) RATE);

        MemorySegment desc = arena.allocate(136, 8);                // SDL_VirtualJoystickDesc, 64-bit
        desc.set(JAVA_INT, 0, 136);                                // version = sizeof
        desc.set(JAVA_SHORT, 4, (short) 1);                        // SDL_JOYSTICK_TYPE_GAMEPAD
        desc.set(JAVA_SHORT, 8, (short) 0x054c);                   // Sony
        desc.set(JAVA_SHORT, 10, (short) 0x0ce6);                  // DualSense
        desc.set(JAVA_SHORT, 12, (short) 6);                       // naxes
        desc.set(JAVA_SHORT, 14, (short) 21);                      // nbuttons, up to the touchpad click
        desc.set(JAVA_SHORT, 20, (short) 1);                       // ntouchpads
        desc.set(JAVA_SHORT, 22, (short) 2);                       // nsensors
        desc.set(JAVA_INT, 28, (1 << 21) - 1);                     // button_mask
        desc.set(JAVA_INT, 32, 0x3f);                              // axis_mask
        desc.set(ADDRESS, 40, arena.allocateFrom("PadLab Virtual Motion Pad"));
        desc.set(ADDRESS, 48, touchpads);
        desc.set(ADDRESS, 56, sensors);

        int id = (int) attach.invokeExact(desc);
        if (id == 0) throw new IllegalStateException("Attach failed: "
                + ((MemorySegment) getError.invokeExact()).reinterpret(1000).getString(0));
        MemorySegment joy = (MemorySegment) openJoystick.invokeExact(id);
        System.out.println("virtual pad attached, id " + id);

        MemorySegment data = arena.allocate(JAVA_FLOAT, 3);
        Orientation truth = new Orientation();
        double dt = 1 / RATE;
        long start = System.nanoTime();
        for (long n = 0; ; n++) {
            double t = n * dt;
            double[] gyro = new double[3];
            if (t >= 2 && t < 4) gyro[0] = Math.toRadians(15);         // pitch: 30° over 2 s
            else if (t >= 4 && t < 6) gyro[2] = Math.toRadians(10);    // roll: 20° over 2 s
            else if (t >= 6 && t < 8) gyro[1] = Math.toRadians(22.5);  // yaw: 45° over 2 s
            truth.integrate(gyro[0], gyro[1], gyro[2], dt);
            double[] up = truth.upInBody();

            long sensorTs = Math.round(t * 1e9) + 1;
            for (int i = 0; i < 3; i++) data.setAtIndex(JAVA_FLOAT, i, (float) (up[i] * Orientation.GRAVITY));
            boolean ok = true;
            if (SEND_SENSORS) {
                ok = (boolean) sendSensor.invokeExact(joy, 1, sensorTs, data, 3);
                for (int i = 0; i < 3; i++) data.setAtIndex(JAVA_FLOAT, i, (float) gyro[i]);
                ok &= (boolean) sendSensor.invokeExact(joy, 2, sensorTs, data, 3);
            }

            double a = t * 2 * Math.PI / 3;
            if (SEND_TOUCH) {
                ok &= (boolean) setTouchpad.invokeExact(joy, 0, 0, t >= 2,
                        (float) (0.5 + 0.3 * Math.cos(a)), (float) (0.5 + 0.3 * Math.sin(a)), 1.0f);
                ok &= (boolean) setTouchpad.invokeExact(joy, 0, 1, t >= 2, 0.8f, 0.3f, 0.5f);
            }
            if (!ok && n % 250 == 0) {
                System.out.println("SDL error: " + ((MemorySegment) getError.invokeExact()).reinterpret(1000).getString(0));
            }

            if (n % (long) (RATE / 2) == 0) {
                System.out.printf("t=%5.1f s  true pitch %+6.1f  yaw %+6.1f  roll %+6.1f%n",
                        t, truth.pitchDegrees(), truth.yawDegrees(), truth.rollDegrees());
            }
            long wait = start + Math.round((n + 1) * dt * 1e9) - System.nanoTime();
            if (wait > 0) Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
        }
    }

    private static MethodHandle fn(SymbolLookup lib, String name, FunctionDescriptor desc) {
        return LINKER.downcallHandle(lib.find(name).orElseThrow(), desc);
    }
}
