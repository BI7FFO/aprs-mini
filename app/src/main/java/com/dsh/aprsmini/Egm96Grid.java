package com.dsh.aprsmini;

/**
 * Bilinear lookup in the bundled 1-degree EGM96 geoid grid.
 *
 * <p>Layout matches the GeographicLib PGM convention: the first row is +90
 * degrees latitude and the last row is -90 degrees, the first column is -180
 * degrees longitude and the last column +180 degrees. Values are geoid
 * undulations in metres.</p>
 *
 * <p>Kept free of Android imports so the desk self test can exercise it.</p>
 */
public final class Egm96Grid {

    public static final int ROWS = 181;
    public static final int COLS = 361;

    private Egm96Grid() {
    }

    /**
     * @param values  row-major grid, {@code ROWS * COLS} entries, north row first
     * @param latitude  degrees, clamped to [-90, 90]
     * @param longitude degrees, wrapped into [-180, 180]
     * @return geoid undulation in metres, or NaN when the grid is unusable
     */
    public static double interpolate(float[] values, double latitude, double longitude) {
        if (values == null || values.length < ROWS * COLS) {
            return Double.NaN;
        }
        if (Double.isNaN(latitude) || Double.isInfinite(latitude)
                || Double.isNaN(longitude) || Double.isInfinite(longitude)) {
            return Double.NaN;
        }
        double lat = Math.max(-90.0, Math.min(90.0, latitude));
        double lon = longitude;
        while (lon < -180.0) {
            lon += 360.0;
        }
        while (lon > 180.0) {
            lon -= 360.0;
        }

        double y = 90.0 - lat;
        double x = lon + 180.0;
        int y0 = (int) Math.floor(y);
        int x0 = (int) Math.floor(x);
        int y1 = Math.min(ROWS - 1, y0 + 1);
        int x1 = Math.min(COLS - 1, x0 + 1);
        y0 = Math.max(0, Math.min(ROWS - 1, y0));
        x0 = Math.max(0, Math.min(COLS - 1, x0));
        double fy = y - y0;
        double fx = x - x0;

        double v00 = values[y0 * COLS + x0];
        double v01 = values[y0 * COLS + x1];
        double v10 = values[y1 * COLS + x0];
        double v11 = values[y1 * COLS + x1];
        double top = v00 + (v01 - v00) * fx;
        double bottom = v10 + (v11 - v10) * fx;
        return top + (bottom - top) * fy;
    }
}
