package com.dsh.aprsmini;

/** Pure heading helpers, kept Android-free for desktop tests. */
public final class HeadingMath {

    private HeadingMath() {
    }

    public static boolean isValid(double heading) {
        return !Double.isNaN(heading) && !Double.isInfinite(heading);
    }

    public static double normalize(double degrees) {
        double result = degrees % 360.0;
        if (result < 0) {
            result += 360.0;
        }
        return result;
    }

    /** Smallest absolute angular distance, 0..180 degrees. */
    public static double angularDifference(double a, double b) {
        if (!isValid(a) || !isValid(b)) {
            return Double.NaN;
        }
        double diff = Math.abs(normalize(a) - normalize(b));
        return diff > 180.0 ? 360.0 - diff : diff;
    }

    /**
     * Single-pole circular low-pass filter. Only the previous filtered heading
     * is used, so a sudden turn is not averaged over a long history.
     */
    public static double circularLowPass(double previous, double raw, double alpha) {
        if (!isValid(previous)) {
            return normalize(raw);
        }
        if (!isValid(raw)) {
            return normalize(previous);
        }
        double a = Math.max(0.0, Math.min(1.0, alpha));
        double p = Math.toRadians(previous);
        double r = Math.toRadians(raw);
        double x = (1.0 - a) * Math.cos(p) + a * Math.cos(r);
        double y = (1.0 - a) * Math.sin(p) + a * Math.sin(r);
        if (Math.abs(x) < 1e-12 && Math.abs(y) < 1e-12) {
            return normalize(raw);
        }
        return normalize(Math.toDegrees(Math.atan2(y, x)));
    }

    /** Initial great-circle bearing from point 1 to point 2, degrees from north. */
    public static double initialBearing(double lat1, double lon1,
                                        double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dl = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2)
                - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        if (Math.abs(x) < 1e-12 && Math.abs(y) < 1e-12) {
            return Double.NaN;
        }
        return normalize(Math.toDegrees(Math.atan2(y, x)));
    }
}
