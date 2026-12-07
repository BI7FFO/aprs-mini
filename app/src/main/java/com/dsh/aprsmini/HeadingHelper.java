package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.GeomagneticField;
import android.hardware.SensorManager;

/**
 * C-style heading resolver:
 *
 *   magnetic compass + declination = true compass
 *   true compass - GPS true course = mount offset
 *
 * GPS course has priority while moving.  The mount offset is learned only from
 * trustworthy straight-line motion and is used only as a low-speed compass
 * fallback.  A persistently different offset is discarded and re-learned.
 */
final class HeadingHelper {

    private static final long RAW_FILTER_MAX_GAP_MS = 15000L;
    private static final long DERIVE_MAX_GAP_MS = 600000L;
    private static final long DERIVE_FILTER_MAX_GAP_MS = 30000L;
    private static final long HOLD_MAX_GAP_MS = 120000L;
    private static final double DERIVE_MIN_DISTANCE_M = 4.0;
    private static final double RAW_ALPHA = 0.65;
    private static final double DERIVED_ALPHA = 0.55;
    private static final double COMPASS_ALPHA = 0.45;

    private static final double GPS_PRIORITY_MIN_SPEED_MPS = 0.8;
    private static final double OFFSET_LEARN_MAX_ACCURACY_M = 20.0;
    private static final double OFFSET_STABLE_TOLERANCE_DEG = 10.0;
    private static final int OFFSET_STABLE_SAMPLES = 4;
    private static final double OFFSET_RELEARN_TOLERANCE_DEG = 20.0;
    private static final int OFFSET_RELEARN_SAMPLES = 5;

    private static double candidateOffset = Double.NaN;
    private static int candidateCount;
    private static int mismatchCount;

    private static double cachedDeclination = Double.NaN;
    private static double cachedLat = Double.NaN;
    private static double cachedLon = Double.NaN;
    private static long cachedAt;

    private HeadingHelper() {
    }

    private static void resetCandidate() {
        candidateOffset = Double.NaN;
        candidateCount = 0;
    }

    static void resetMountOffset(Context context) {
        SharedPreferences p = Prefs.sp(context);
        p.edit().remove(Prefs.COMPASS_OFFSET)
                .putBoolean(Prefs.COMPASS_OFFSET_VERSION, true).apply();
        resetCandidate();
        mismatchCount = 0;
    }

    private static void migrateOldOffset(SharedPreferences p) {
        if (p.getBoolean(Prefs.COMPASS_OFFSET_VERSION, false)) {
            return;
        }
        // Old values contained declination + mount offset.  They cannot be
        // converted without the original location, so start clean once.
        p.edit().remove(Prefs.COMPASS_OFFSET)
                .putBoolean(Prefs.COMPASS_OFFSET_VERSION, true).apply();
        resetCandidate();
        mismatchCount = 0;
    }

    /** Faster learning only when the GPS fix is genuinely precise. */
    private static double learnMinSpeed(double gpsAccuracy) {
        if (Double.isNaN(gpsAccuracy) || Double.isInfinite(gpsAccuracy)) {
            return 3.0;
        }
        if (gpsAccuracy <= 10.0) {
            return 2.0;
        }
        if (gpsAccuracy <= OFFSET_LEARN_MAX_ACCURACY_M) {
            return 2.5;
        }
        return Double.POSITIVE_INFINITY;
    }

    private static double declination(double lat, double lon, double altitude, long time) {
        if (!Double.isNaN(cachedDeclination)
                && Math.abs(lat - cachedLat) < 0.01
                && Math.abs(lon - cachedLon) < 0.01
                && Math.abs(System.currentTimeMillis() - cachedAt) < 600000L) {
            return cachedDeclination;
        }
        try {
            float alt = Double.isNaN(altitude) || Double.isInfinite(altitude)
                    ? 0f : (float) altitude;
            GeomagneticField field = new GeomagneticField(
                    (float) lat, (float) lon, alt, time);
            cachedDeclination = field.getDeclination();
            cachedLat = lat;
            cachedLon = lon;
            cachedAt = System.currentTimeMillis();
            return cachedDeclination;
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    static double resolve(Context context, double lat, double lon, double altitude,
                          long fixTime, double rawBearing, double speedMps,
                          double gpsAccuracy) {
        SharedPreferences p = Prefs.sp(context);
        migrateOldOffset(p);
        long now = fixTime > 0 ? fixTime : System.currentTimeMillis();
        double prevLat = Prefs.getDouble(p, Prefs.MOTION_LAT, Double.NaN);
        double prevLon = Prefs.getDouble(p, Prefs.MOTION_LON, Double.NaN);
        long prevTime = Prefs.getLong(p, Prefs.MOTION_TIME, 0L);
        double prevHeading = Prefs.getDouble(p, Prefs.MOTION_HEADING, Double.NaN);
        long gap = prevTime > 0 ? now - prevTime : Long.MAX_VALUE;

        double magnetic = CompassHelper.heading();
        int compassAccuracy = CompassHelper.accuracy();
        boolean compassValid = HeadingMath.isValid(magnetic);
        boolean compassReliable = compassAccuracy < 0
                || compassAccuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM;
        boolean speedValid = HeadingMath.isValid(speedMps);
        boolean bearingValid = HeadingMath.isValid(rawBearing);
        double declination = compassValid
                ? declination(lat, lon, altitude, now) : Double.NaN;
        boolean gpsCourseTrusted = bearingValid && speedValid
                && speedMps >= GPS_PRIORITY_MIN_SPEED_MPS
                && (Double.isNaN(gpsAccuracy) || gpsAccuracy <= 50.0);
        double learnMinSpeed = learnMinSpeed(gpsAccuracy);
        boolean learnTrusted = bearingValid && speedValid
                && speedMps >= learnMinSpeed
                && gap >= 1000L
                && HeadingMath.isValid(declination)
                && compassValid && compassReliable
                && (Double.isNaN(gpsAccuracy) || gpsAccuracy <= OFFSET_LEARN_MAX_ACCURACY_M);

        double trueCompass = Double.NaN;
        if (compassValid && HeadingMath.isValid(declination)) {
            trueCompass = HeadingMath.normalize(magnetic + declination);
        } else if (compassValid) {
            trueCompass = HeadingMath.normalize(magnetic);
        }

        double mount = Prefs.getDouble(p, Prefs.COMPASS_OFFSET, Double.NaN);
        if (HeadingMath.isValid(mount) && !HeadingMath.isValid(trueCompass)) {
            mount = Double.NaN;
        }
        if (learnTrusted && HeadingMath.isValid(trueCompass)) {
            double observed = HeadingMath.normalize(trueCompass - rawBearing);
            if (HeadingMath.isValid(mount)) {
                double diff = HeadingMath.angularDifference(mount, observed);
                if (HeadingMath.isValid(diff)
                        && diff > OFFSET_RELEARN_TOLERANCE_DEG) {
                    mismatchCount++;
                    if (mismatchCount >= OFFSET_RELEARN_SAMPLES) {
                        // Mount was moved or the magnetic environment changed.
                        p.edit().remove(Prefs.COMPASS_OFFSET).apply();
                        mount = Double.NaN;
                        resetCandidate();
                        mismatchCount = 0;
                    }
                } else {
                    mismatchCount = 0;
                }
            }
            if (!HeadingMath.isValid(mount)) {
                if (HeadingMath.isValid(candidateOffset)
                        && HeadingMath.angularDifference(candidateOffset, observed)
                        <= OFFSET_STABLE_TOLERANCE_DEG) {
                    candidateOffset = HeadingMath.circularLowPass(
                            candidateOffset, observed, 0.30);
                    candidateCount++;
                } else {
                    candidateOffset = observed;
                    candidateCount = 1;
                }
                if (candidateCount >= OFFSET_STABLE_SAMPLES) {
                    mount = HeadingMath.normalize(candidateOffset);
                    Prefs.putDouble(p, Prefs.COMPASS_OFFSET, mount);
                    resetCandidate();
                    mismatchCount = 0;
                }
            }
        } else {
            resetCandidate();
            mismatchCount = 0;
        }

        double base = Double.NaN;
        if (bearingValid && gpsCourseTrusted) {
            double raw = HeadingMath.normalize(rawBearing);
            if (HeadingMath.isValid(prevHeading) && gap >= 0
                    && gap <= RAW_FILTER_MAX_GAP_MS) {
                base = HeadingMath.circularLowPass(prevHeading, raw, RAW_ALPHA);
            } else {
                base = raw;
            }
        } else if (!bearingValid && !Double.isNaN(prevLat) && !Double.isNaN(prevLon)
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
        if (gpsCourseTrusted && HeadingMath.isValid(base)) {
            result = base;
        } else if (compassValid && compassReliable && HeadingMath.isValid(trueCompass)) {
            double corrected = HeadingMath.isValid(mount)
                    ? HeadingMath.normalize(trueCompass - mount) : trueCompass;
            result = HeadingMath.isValid(prevHeading) && gap >= 0
                    && gap <= RAW_FILTER_MAX_GAP_MS
                    ? HeadingMath.circularLowPass(prevHeading, corrected, COMPASS_ALPHA)
                    : corrected;
        }
        if (!HeadingMath.isValid(result) && HeadingMath.isValid(base)) {
            result = base;
        }
        if (!HeadingMath.isValid(result) && compassValid && compassReliable
                && HeadingMath.isValid(trueCompass)) {
            result = trueCompass;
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
