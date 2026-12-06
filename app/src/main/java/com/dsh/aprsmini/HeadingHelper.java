package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Resolves a heading for car use:
 * 1. take GPS/NMEA course when available;
 * 2. otherwise derive it from the previous position if the car moved enough;
 * 3. otherwise briefly hold the last heading.
 *
 * Only the previous heading is used for light circular filtering. There is no
 * multi-frame averaging and no speed filtering.
 */
final class HeadingHelper {

    private static final long RAW_FILTER_MAX_GAP_MS = 15000L;
    private static final long DERIVE_MAX_GAP_MS = 600000L;
    private static final long DERIVE_FILTER_MAX_GAP_MS = 30000L;
    private static final long HOLD_MAX_GAP_MS = 120000L;
    private static final double DERIVE_MIN_DISTANCE_M = 3.0;
    private static final double RAW_ALPHA = 0.65;
    private static final double DERIVED_ALPHA = 0.55;

    private HeadingHelper() {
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

        double result = Double.NaN;
        if (HeadingMath.isValid(rawBearing)) {
            double raw = HeadingMath.normalize(rawBearing);
            if (HeadingMath.isValid(prevHeading) && gap >= 0
                    && gap <= RAW_FILTER_MAX_GAP_MS) {
                result = HeadingMath.circularLowPass(prevHeading, raw, RAW_ALPHA);
            } else {
                result = raw;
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
                        result = HeadingMath.circularLowPass(
                                prevHeading, derived, DERIVED_ALPHA);
                    } else {
                        result = derived;
                    }
                }
            }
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
