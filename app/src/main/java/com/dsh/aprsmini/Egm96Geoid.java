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
 * latitude +90 down to -90 and longitude -180 to +180, matching the
 * GeographicLib PGM convention. Interpolation lives in {@link Egm96Grid} so the
 * desk self test can verify it without an Android runtime.</p>
 */
public final class Egm96Geoid {

    public static final int ROWS = Egm96Grid.ROWS;
    public static final int COLS = Egm96Grid.COLS;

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
        return Egm96Grid.interpolate(values, latitude, longitude);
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
