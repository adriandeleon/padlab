package dev.padlab;

/**
 * Estimates a controller's orientation from its gyroscope and accelerometer.
 *
 * <p>The gyroscope rates are integrated into a quaternion. The accelerometer, which
 * measures gravity while the controller isn't being shaken, slowly pulls the estimate's
 * "up" direction towards the measured one, so tilt (pitch and roll) doesn't drift.
 * Nothing corrects yaw, so it drifts slowly over time; {@link #reset()} zeroes it.
 *
 * <p>Axes follow SDL: +X right, +Y up, +Z towards the player. Gyroscope rates are in
 * radians per second, counter-clockwise positive; accelerometer values in m/s².
 * Not thread-safe.
 */
public final class Orientation {

    public static final double GRAVITY = 9.80665;

    /** How strongly the accelerometer corrects tilt, in 1/s. */
    private static final double TILT_GAIN = 1.0;

    // Body-to-world rotation
    private double w = 1, x, y, z;
    private boolean levelled;   // tilt taken from the accelerometer yet?

    /** Back to level and facing forward; tilt is taken from the next accelerometer reading. */
    public void reset() {
        w = 1;
        x = y = z = 0;
        levelled = false;
    }

    /**
     * Advances the estimate by {@code dt} seconds.
     *
     * @param gyro  rotation rates in rad/s (pitch, yaw, roll)
     * @param accel latest acceleration in m/s², or null if the controller has no accelerometer
     */
    public void update(double[] gyro, double[] accel, double dt) {
        double gx = gyro[0], gy = gyro[1], gz = gyro[2];
        if (accel != null) {
            double norm = Math.sqrt(accel[0] * accel[0] + accel[1] * accel[1] + accel[2] * accel[2]);
            // Only trust it as "up" while it is close to plain gravity.
            if (norm > 0.8 * GRAVITY && norm < 1.2 * GRAVITY) {
                double ax = accel[0] / norm, ay = accel[1] / norm, az = accel[2] / norm;
                if (!levelled) {
                    levelFrom(ax, ay, az);
                } else {
                    double[] v = upInBody();
                    // Rotating by a × v moves the estimated up direction towards the measured one.
                    gx += TILT_GAIN * (ay * v[2] - az * v[1]);
                    gy += TILT_GAIN * (az * v[0] - ax * v[2]);
                    gz += TILT_GAIN * (ax * v[1] - ay * v[0]);
                }
            }
        }
        integrate(gx, gy, gz, dt);
    }

    /** Rotates by body rates (rad/s) for {@code dt} seconds, with no correction. */
    public void integrate(double gx, double gy, double gz, double dt) {
        double h = 0.5 * dt;
        double nw = w + h * (-x * gx - y * gy - z * gz);
        double nx = x + h * (w * gx + y * gz - z * gy);
        double ny = y + h * (w * gy - x * gz + z * gx);
        double nz = z + h * (w * gz + x * gy - y * gx);
        double n = Math.sqrt(nw * nw + nx * nx + ny * ny + nz * nz);
        w = nw / n;
        x = nx / n;
        y = ny / n;
        z = nz / n;
    }

    /** Sets pitch and roll from the measured up direction (unit vector, body frame), with yaw 0. */
    private void levelFrom(double ax, double ay, double az) {
        // Up in body axes is (cos p · sin r, cos p · cos r, -sin p) for pitch p and roll r.
        double p = Math.asin(Math.clamp(-az, -1, 1));
        double r = Math.atan2(ax, ay);
        // Rotation = pitch about X, then roll about Z: q = qx(p) ⊗ qz(r)
        double cp = Math.cos(p / 2), sp = Math.sin(p / 2), cr = Math.cos(r / 2), sr = Math.sin(r / 2);
        w = cp * cr;
        x = sp * cr;
        y = -sp * sr;
        z = cp * sr;
        levelled = true;
    }

    /** World up (0, 1, 0) expressed in the controller's own axes. */
    public double[] upInBody() {
        return new double[]{2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x)};
    }

    /** Body-to-world rotation as {w, x, y, z}. */
    public double[] quaternion() {
        return new double[]{w, x, y, z};
    }

    /** Nose up is positive, in degrees. */
    public double pitchDegrees() {
        double r12 = 2 * (y * z - w * x);
        return Math.toDegrees(Math.asin(Math.clamp(-r12, -1, 1)));
    }

    /** Right side up (tilted left) is positive, in degrees. */
    public double rollDegrees() {
        double r10 = 2 * (x * y + w * z), r11 = 1 - 2 * (x * x + z * z);
        return Math.toDegrees(Math.atan2(r10, r11));
    }

    /** Turned left is positive, in degrees. */
    public double yawDegrees() {
        double r02 = 2 * (x * z + w * y), r22 = 1 - 2 * (x * x + y * y);
        return Math.toDegrees(Math.atan2(r02, r22));
    }
}
