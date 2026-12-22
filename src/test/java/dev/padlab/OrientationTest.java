package dev.padlab;

import org.junit.jupiter.api.Test;

import static dev.padlab.Orientation.GRAVITY;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class OrientationTest {

    private static final double[] LEVEL = {0, GRAVITY, 0};
    private static final double STEP = 1 / 250.0;

    private static void run(Orientation o, double seconds, double[] gyro, double[] accel) {
        for (int i = 0; i < Math.round(seconds / STEP); i++) o.update(gyro, accel, STEP);
    }

    /** Turns 20° nose up with no correction, in small steps. */
    private static void drift(Orientation o) {
        for (int i = 0; i < 250; i++) o.integrate(Math.toRadians(20), 0, 0, STEP);
    }

    @Test
    void levelAndStillStaysLevel() {
        Orientation o = new Orientation();
        run(o, 2, new double[3], LEVEL);
        assertEquals(0, o.pitchDegrees(), 1e-6);
        assertEquals(0, o.rollDegrees(), 1e-6);
        assertEquals(0, o.yawDegrees(), 1e-6);
        assertArrayEquals(new double[]{0, 1, 0}, o.upInBody(), 1e-9);
    }

    @Test
    void turningLeftAt90DegreesPerSecondForOneSecond() {
        Orientation o = new Orientation();
        run(o, 1, new double[]{0, Math.toRadians(90), 0}, LEVEL);
        assertEquals(90, o.yawDegrees(), 0.1);
        assertEquals(0, o.pitchDegrees(), 0.1);
        assertEquals(0, o.rollDegrees(), 0.1);
    }

    @Test
    void gyroAloneTracksPitchAndRoll() {
        Orientation o = new Orientation();
        run(o, 0.5, new double[]{Math.toRadians(60), 0, 0}, null);   // nose up 30°
        assertEquals(30, o.pitchDegrees(), 0.1);
        o.reset();
        run(o, 0.5, new double[]{0, 0, Math.toRadians(40)}, null);   // right side up 20°
        assertEquals(20, o.rollDegrees(), 0.1);
    }

    @Test
    void firstAccelerometerReadingSetsTheTilt() {
        Orientation o = new Orientation();
        double p = Math.toRadians(25);
        // Nose up 25°: "up" leans towards the front of the controller (-z, away from the player).
        o.update(new double[3], new double[]{0, GRAVITY * Math.cos(p), -GRAVITY * Math.sin(p)}, STEP);
        assertEquals(25, o.pitchDegrees(), 0.1);
        assertEquals(0, o.yawDegrees(), 0.1);
    }

    @Test
    void accelerometerPullsDriftedTiltBack() {
        Orientation o = new Orientation();
        o.update(new double[3], LEVEL, STEP);                    // levelled
        drift(o);                                                // pretend the gyro drifted 20° nose up
        assertEquals(20, o.pitchDegrees(), 0.1);
        run(o, 5, new double[3], LEVEL);                         // held level for 5 s
        assertEquals(0, o.pitchDegrees(), 0.5);
    }

    @Test
    void shakingIsNotTakenAsGravity() {
        Orientation o = new Orientation();
        o.update(new double[3], LEVEL, STEP);
        drift(o);
        run(o, 5, new double[3], new double[]{0, 3 * GRAVITY, 0});   // 3 g: being shaken
        assertEquals(20, o.pitchDegrees(), 0.1);
    }

    @Test
    void levellingFromATiltedReadingLeavesYawAtZero() {
        Orientation truth = new Orientation();
        for (int i = 0; i < 250; i++) truth.integrate(Math.toRadians(30), 0, 0, STEP);   // nose up 30°
        for (int i = 0; i < 250; i++) truth.integrate(0, 0, Math.toRadians(-40), STEP);  // then roll 40°
        double[] up = truth.upInBody();
        Orientation o = new Orientation();
        o.update(new double[3], new double[]{up[0] * GRAVITY, up[1] * GRAVITY, up[2] * GRAVITY}, STEP);
        assertEquals(truth.pitchDegrees(), o.pitchDegrees(), 0.1);
        assertEquals(truth.rollDegrees(), o.rollDegrees(), 0.1);
        assertEquals(0, o.yawDegrees(), 1e-6);
        assertArrayEquals(up, o.upInBody(), 1e-6);
    }

    @Test
    void upsideDownIsLevelledToo() {
        Orientation o = new Orientation();
        o.update(new double[3], new double[]{0, -GRAVITY, 0}, STEP);
        assertArrayEquals(new double[]{0, -1, 0}, o.upInBody(), 1e-9);
    }

    @Test
    void resetZeroesYaw() {
        Orientation o = new Orientation();
        run(o, 1, new double[]{0, Math.toRadians(45), 0}, LEVEL);
        o.reset();
        o.update(new double[3], LEVEL, STEP);
        assertEquals(0, o.yawDegrees(), 1e-6);
    }
}
