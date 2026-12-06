package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Resolves a heading for car use:
 * 1. apply a learned compass mount offset whenever available;
 * 2. use GPS/NMEA course when available;
 * 3. otherwise derive it from the previous position if moved enough;
 * 4. otherwise briefly hold the last heading.
 */
final class HeadingHelper {

    private static final long RAW_FILTER_MAX_GAP_MS = 15000L;
    private static final long DERIVE_MAX_GAP_MS = 600000L;
    private static final long DERIVE_FILTER_MAX_GAP_MS = 30000L;
    private static final long HOLD_MAX_GAP_MS = 120000L;
    private static final double DERIVE_MIN_DISTANCE_M = 3.0;
    private static final double RAW_ALPHA = 0.65;
    private static final double DERIVED_ALPHA = 0.55;

    private static final double COMPASS_STOP_SPEED_MPS = 0.5;
    private static final double OFFSET_CHECK_MIN_SPEED_MPS = 0.8;
    private static final double OFFSET_LEARN_MIN_SPEED_MPS = 3.0;
    private static final double OFFSET_MATCH_TOLERANCE_DEG = 25.0;
    private static final double OFFSET_STABLE_TOLERANCE_DEG = 15.0;
    private static final int OFFSET_STABLE_SAMPLES = 3;

    private static double candidateOffset = Double.NaN;
    private static int candidateCount;

    private HeadingHelper() {
    }

    private static void resetCandidate() {
        candidateOffset = Double.NaN;
        candidateCount = 0;
    }

    static void resetMountOffset(Context context) {
        Prefs.sp(context).edit().remove(Prefs.COMPASS_OFFSET).apply();
        resetCandidate();
    }

    static double resolve(Context context, double lat, double lon, long fixTime,
                          double rawBearing, double speedMps) {
        SharedPreferences p = Prefs.sp(context);
        long now = fixTime > 0 ? fixTime : System.currentTimeMillis();
        double prevLat = Prefs.getDouble(p, Prefs.MOTION_LAT, Double.NaN);
        double prevLon = Prefs.getDouble(p, Prefs.MOTION_LON, Double.NaN);
        long prevTime = Prefs.getLong(p, Prefs.MOTION_TIME, 0L);
        double prevHeading = Prefs.getDouble(p, Prefs.MOTION_HEADING, Double.NaN);
        long gap = prevTime > 0 ? now - prevTime : Long.MAX_VALUE;

        double compass = CompassHelper.heading();
        boolean compassValid = HeadingMath.isValid(compass);
        boolean slow = HeadingMath.isValid(speedMps)
                && speedMps < COMPASS_STOP_SPEED_MPS;
        boolean autoOffset = !Prefs.altManual(p);
        if (!autoOffset) {
            resetCandidate();
        }
        double mount = Prefs.getDouble(p, Prefs.COMPASS_OFFSET, Double.NaN);

        if (autoOffset && !slow && compassValid
                && HeadingMath.isValid(rawBearing)
                && HeadingMath.isValid(speedMps)
                && speedMps >= OFFSET_CHECK_MIN_SPEED_MPS) {
            double observed = HeadingMath.normalize(compass - rawBearing);
            if (HeadingMath.isValid(mount)) {
                double diff = HeadingMath.angularDifference(mount, observed);
                if (HeadingMath.isValid(diff)
                        && diff > OFFSET_MATCH_TOLERANCE_DEG) {
                    p.edit().remove(Prefs.COMPASS_OFFSET).apply();
                    mount = Double.NaN;
                    resetCandidate();
                }
            }
            if (!HeadingMath.isValid(mount)
                    && speedMps >= OFFSET_LEARN_MIN_SPEED_MPS) {
                if (HeadingMath.isValid(candidateOffset)
                        && HeadingMath.isValid(HeadingMath.angularDifference(
                        candidateOffset, observed))
                        && HeadingMath.angularDifference(candidateOffset, observed)
                        <= OFFSET_STABLE_TOLERANCE_DEG) {
                    candidateOffset = HeadingMath.circularLowPass(
                            candidateOffset, observed, 0.35);
                    candidateCount++;
                } else {
                    candidateOffset = observed;
                    candidateCount = 1;
                }
                if (candidateCount >= OFFSET_STABLE_SAMPLES) {
                    mount = candidateOffset;
                    Prefs.putDouble(p, Prefs.COMPASS_OFFSET, mount);
                    candidateCount = 0;
                }
            }
        }
        if (slow) {
            resetCandidate();
        }

        double base = Double.NaN;
        if (HeadingMath.isValid(rawBearing)) {
            double raw = HeadingMath.normalize(rawBearing);
            if (HeadingMath.isValid(prevHeading) && gap >= 0
                    && gap <= RAW_FILTER_MAX_GAP_MS) {
                base = HeadingMath.circularLowPass(prevHeading, raw, RAW_ALPHA);
            } else {
                base = raw;
            }
        } else if (!Double.isNaN(prevLat) && !Double.isNaN(prevLon)
                && prevTime > 0 && gap >= 1000L && gap <= DERIVE_MAX_GAP_MS
                && (Double.isNaN(speedMps) || speedMps > 0.5)) {
            double distance = AprsPacket.distanceMeters(prevLat, prevLon, lat, lon);
            if (distance >= DERIVE_MIN_DISTANCE_M) {
                double derived = HeadingMath.initialBearing(prevLat, prevLon, lat, lon);
                if (HeadingMath.isValid(derived)) {
                    if (HeadingMath.isValid(prevHeading)
                            && gap <= DERIVE_FILTER_MAX_GAP_MS) {
                        base = HeadingMath.circularLowPass(
                                prevHeading, derived, DERIVED_ALPHA);
                    } else {
                        base = derived;
                    }
                }
            }
        }

        double result = Double.NaN;
        if (compassValid && HeadingMath.isValid(mount)) {
            double corrected = HeadingMath.normalize(compass - mount);
            result = HeadingMath.isValid(prevHeading) && gap >= 0
                    && gap <= RAW_FILTER_MAX_GAP_MS
                    ? HeadingMath.circularLowPass(
                    prevHeading, corrected, slow ? 0.40 : 0.65)
                    : corrected;
        } else if (slow && compassValid) {
            result = HeadingMath.isValid(prevHeading) && gap >= 0
                    && gap <= RAW_FILTER_MAX_GAP_MS
                    ? HeadingMath.circularLowPass(prevHeading, compass, 0.45)
                    : compass;
        }

        if (!HeadingMath.isValid(result) && HeadingMath.isValid(base)) {
            result = base;
        }
        if (!HeadingMath.isValid(result) && compassValid) {
            result = compass;
        }
        if (!HeadingMath.isValid(result) && HeadingMath.isValid(prevHeading)
                && prevTime > 0 && gap >= 0 && gap <= HOLD_MAX_GAP_MS) {
            result = prevHeading;
        }

        SharedPreferences.Editor editor = p.edit()
                .putString(Prefs.MOTION_LAT, Double.toString(lat))
                .putString(Prefs.MOTION_LON, Double.toString(lon))
                .putLong(Prefs.MOTION_TIME, now);
        if (HeadingMath.isValid(result)) {
            editor.putString(Prefs.MOTION_HEADING, Double.toString(result));
        } else {
            editor.remove(Prefs.MOTION_HEADING);
        }
        editor.apply();
        return HeadingMath.isValid(result) ? HeadingMath.normalize(result) : Double.NaN;
    }
}
