package com.dsh.aprsmini;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Last-resort altitude lookup. This is only called when the device reports no
 * GPS/NMEA altitude and the user has left the online lookup option enabled.
 */
public final class ElevationClient {

    private static final int CONNECT_TIMEOUT_MS = 3500;
    private static final int READ_TIMEOUT_MS = 3500;

    private ElevationClient() {
    }

    public static Double lookup(double lat, double lon) {
        HttpURLConnection connection = null;
        try {
            String url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/elevation?latitude=%.6f&longitude=%.6f",
                    lat, lon);
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "APRSMini/1.0");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            InputStream stream = connection.getInputStream();
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    body.append(line);
                }
            }
            JSONObject json = new JSONObject(body.toString());
            JSONArray values = json.optJSONArray("elevation");
            if (values == null || values.length() == 0) {
                return null;
            }
            double value = values.optDouble(0, Double.NaN);
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return null;
            }
            return value;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
