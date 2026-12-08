package com.dsh.aprsmini;

/** Minimal NMEA 0183 parser for GGA altitude and RMC/VTG motion. */
public final class NmeaParser {

    public static final class Data {
        public double altitudeMeters = Double.NaN;
        public double speedKnots = Double.NaN;
        public double courseDegrees = Double.NaN;
        /** Vertical dilution of precision from GSA, NaN when not reported. */
        public double verticalDop = Double.NaN;
        public long updatedAt = 0L;
    }

    private NmeaParser() {
    }

    public static boolean parse(String sentence, Data out) {
        if (sentence == null || out == null) {
            return false;
        }
        String s = sentence.trim();
        if (!s.startsWith("$")) {
            return false;
        }
        int star = s.indexOf('*');
        if (star >= 0) {
            s = s.substring(0, star);
        }
        String[] f = s.split(",", -1);
        if (f.length == 0) {
            return false;
        }
        String type = f[0];
        boolean changed = false;
        try {
            if (type.endsWith("GGA") && f.length > 9) {
                int quality = parseInt(f[6], -1);
                double alt = parseDouble(f[9]);
                if (quality > 0 && !Double.isNaN(alt)) {
                    out.altitudeMeters = alt;
                    changed = true;
                }
            } else if (type.endsWith("RMC") && f.length > 8) {
                if ("A".equalsIgnoreCase(f[2])) {
                    double knots = parseDouble(f[7]);
                    double course = parseDouble(f[8]);
                    if (!Double.isNaN(knots)) {
                        out.speedKnots = knots;
                        changed = true;
                    }
                    if (!Double.isNaN(course)) {
                        out.courseDegrees = course;
                        changed = true;
                    }
                }
            } else if (type.endsWith("VTG") && f.length > 7) {
                double course = parseDouble(f[1]);
                double knots = parseDouble(f[5]);
                if (!Double.isNaN(course)) {
                    out.courseDegrees = course;
                    changed = true;
                }
                if (!Double.isNaN(knots)) {
                    out.speedKnots = knots;
                    changed = true;
                }
            } else if (type.endsWith("GSA") && f.length > 17) {
                // $--GSA,mode,fixType,sv...*cs, then PDOP, HDOP, VDOP.
                int fixType = parseInt(f[2], 0);
                double vdop = parseDouble(f[17]);
                if (fixType >= 2 && !Double.isNaN(vdop) && vdop > 0) {
                    out.verticalDop = vdop;
                    changed = true;
                }
            }
        } catch (RuntimeException ignored) {
            return false;
        }
        if (changed) {
            out.updatedAt = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    public static double knotsToMetersPerSecond(double knots) {
        return knots / 1.9438444924406;
    }

    public static double metersPerSecondToKnots(double mps) {
        return mps * 1.9438444924406;
    }

    public static double metersPerSecondToKmh(double mps) {
        return mps * 3.6;
    }

    /**
     * Converts a vertical DOP into a one-sigma vertical accuracy in metres.
     * The user equivalent range error is around 4 m for a consumer receiver,
     * which is a rough but honest order of magnitude.
     */
    public static double verticalSigmaMeters(double verticalDop) {
        if (Double.isNaN(verticalDop) || Double.isInfinite(verticalDop) || verticalDop <= 0) {
            return Double.NaN;
        }
        return Math.max(2.0, Math.min(50.0, verticalDop * 4.0));
    }

    private static double parseDouble(String value) {
        if (value == null || value.trim().isEmpty()) {
            return Double.NaN;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static int parseInt(String value, int def) {
        if (value == null || value.trim().isEmpty()) {
            return def;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
