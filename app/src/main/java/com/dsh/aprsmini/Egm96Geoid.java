package com.dsh.aprsmini;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Small, offline EGM96 geoid grid.
 *
 * <p>The bundled asset is a 1-degree sampling of the NGA/NASA EGM96 15-minute
 * WW15MGH geoid grid. Values are geoid undulations in metres, row-major from
 * latitude -90 to +90 and longitude -180 to +180.</p>
 */
public final class Egm96Geoid {

    public static final int ROWS = 181;
    public static final int COLS = 361;

    private static float[] grid;
    private static boolean loadFailed;

    private Egm96Geoid() {
    }

    /**
     * @return EGM96 geoid undulation in metres, or NaN if the asset is missing.
     */
    public static double height(Context context, double latitude, double longitude) {
        float[] values = load(context);
        if (values == null) {
            return Double.NaN;
        }
        double lat = latitude;
        if (Double.isNaN(lat) || Double.isInfinite(lat)) {
            return Double.NaN;
        }
        lat = Math.max(-90.0, Math.min(90.0, lat));
        double lon = longitude;
        if (Double.isNaN(lon) || Double.isInfinite(lon)) {
            return Double.NaN;
        }
        while (lon < -180.0) {
            lon += 360.0;
        }
        while (lon > 180.0) {
            lon -= 360.0;
        }

        double y = lat + 90.0;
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

    private static synchronized float[] load(Context context) {
        if (grid != null || loadFailed) {
            return grid;
        }
        try {
            Context app = context.getApplicationContext();
            AssetManager assets = app.getAssets();
            try (InputStream in = assets.open("egm96_1deg.bin")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(ROWS * COLS * 4);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                byte[] bytes = out.toByteArray();
                if (bytes.length != ROWS * COLS * 4) {
                    loadFailed = true;
                    return null;
                }
                FloatBuffer floats = ByteBuffer.wrap(bytes)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .asFloatBuffer();
                float[] values = new float[ROWS * COLS];
                floats.get(values);
                grid = values;
                return grid;
            }
        } catch (Exception e) {
            loadFailed = true;
            return null;
        }
    }
}
