package com.dsh.aprsmini;

/**
 * One-dimensional Kalman filter for one altitude stream.
 *
 * <p>The measurement variance comes from the source's own vertical accuracy, so
 * a poor fix barely moves the estimate while a good one pulls it in. The process
 * variance follows the motion state: a station that is not moving keeps a very
 * small process noise and therefore averages over its whole dwell time, which is
 * the part a barometer would normally provide.</p>
 *
 * <p>A 4-sigma gate rejects isolated jumps (multipath, a fix taken under a
 * bridge). Three rejected fixes in a row are treated as a real level change and
 * the filter restarts from the measurement, so the estimate can never stay
 * pinned to a stale value.</p>
 */
public final class AltitudeFilter {

    /** Process variance per second for a stationary receiver, m^2/s. */
    private static final double Q_STATIC = 0.0025;
    /** Process variance per second while walking, m^2/s. */
    private static final double Q_WALK = 1.0;
    /** Process variance per second while riding a bike or a slow vehicle, m^2/s. */
    private static final double Q_RIDE = 8.0;
    /** Process variance per second in a fast vehicle, m^2/s. */
    private static final double Q_FAST = 50.0;

    private static final double MIN_SIGMA = 0.3;
    private static final double MAX_SIGMA = 80.0;
    private static final double GATE_SIGMA = 4.0;
    private static final int RECOVER_AFTER = 3;
    private static final long MAX_GAP_MS = 180000L;
    private static final double STATIONARY_SPEED_MPS = 0.6;

    private double value = Double.NaN;
    private double variance = Double.NaN;
    private long lastTime;
    private int rejectStreak;

    /** Forgets the current estimate; the next update restarts from scratch. */
    public void reset() {
        value = Double.NaN;
        variance = Double.NaN;
        lastTime = 0L;
        rejectStreak = 0;
    }

    public boolean hasValue() {
        return !Double.isNaN(value);
    }

    /** Current smoothed altitude in metres, or NaN before the first update. */
    public double value() {
        return value;
    }

    /** One-sigma uncertainty of {@link #value()} in metres, or NaN. */
    public double sigma() {
        return Double.isNaN(variance) ? Double.NaN : Math.sqrt(variance);
    }

    /**
     * @param timeMs      fix timestamp, milliseconds; non-increasing values restart the filter
     * @param measurement altitude in metres above mean sea level
     * @param sigmaMeters one-sigma vertical accuracy of the measurement
     * @param speedMps    ground speed used to pick the process noise, NaN when unknown
     * @return the filtered altitude
     */
    public double update(long timeMs, double measurement, double sigmaMeters,
                         double speedMps) {
        if (Double.isNaN(measurement) || Double.isInfinite(measurement)) {
            return value;
        }
        double sigma = Double.isNaN(sigmaMeters) ? 15.0 : sigmaMeters;
        sigma = Math.max(MIN_SIGMA, Math.min(MAX_SIGMA, sigma));
        double r = sigma * sigma;

        if (Double.isNaN(value) || lastTime <= 0L || timeMs <= 0L
                || timeMs < lastTime || timeMs - lastTime > MAX_GAP_MS) {
            value = measurement;
            variance = r;
            lastTime = timeMs > 0L ? timeMs : System.currentTimeMillis();
            rejectStreak = 0;
            return value;
        }

        double dt = Math.min((timeMs - lastTime) / 1000.0, 60.0);
        lastTime = timeMs;
        variance += processNoise(speedMps) * dt;

        double innovation = measurement - value;
        double s = variance + r;
        if (Math.abs(innovation) > GATE_SIGMA * Math.sqrt(s)) {
            rejectStreak++;
            if (rejectStreak >= RECOVER_AFTER) {
                value = measurement;
                variance = r;
                rejectStreak = 0;
                return value;
            }
            variance = Math.min(variance * 4.0, 900.0);
            return value;
        }

        rejectStreak = 0;
        double gain = variance / s;
        value += gain * innovation;
        variance = Math.max(0.0025, (1.0 - gain) * variance);
        return value;
    }

    private static double processNoise(double speedMps) {
        if (Double.isNaN(speedMps) || Double.isInfinite(speedMps)) {
            return Q_WALK;
        }
        if (speedMps < STATIONARY_SPEED_MPS) {
            return Q_STATIC;
        }
        if (speedMps < 2.0) {
            return Q_WALK;
        }
        return speedMps < 8.0 ? Q_RIDE : Q_FAST;
    }
}
