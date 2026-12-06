package com.dsh.aprsmini;

import org.json.JSONException;
import org.json.JSONObject;

public final class RecordEntry {
    public final long time;
    public final String transport;
    public final String type;
    public final String from;
    public final String to;
    public final String comment;
    public final String message;
    public final String raw;
    public final double lat;
    public final double lon;
    public final boolean hasPosition;

    public RecordEntry(long time, String transport, String type, String from, String to,
                       String comment, String message, String raw,
                       double lat, double lon, boolean hasPosition) {
        this.time = time;
        this.transport = transport;
        this.type = type;
        this.from = from;
        this.to = to;
        this.comment = comment;
        this.message = message;
        this.raw = raw;
        this.lat = lat;
        this.lon = lon;
        this.hasPosition = hasPosition;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("time", time);
            o.put("transport", transport);
            o.put("type", type);
            o.put("from", from);
            o.put("to", to);
            o.put("comment", comment);
            o.put("message", message);
            o.put("raw", raw);
            o.put("lat", lat);
            o.put("lon", lon);
            o.put("hasPosition", hasPosition);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static RecordEntry fromJson(JSONObject o) {
        return new RecordEntry(
                o.optLong("time", 0L),
                o.optString("transport", ""),
                o.optString("type", ""),
                o.optString("from", ""),
                o.optString("to", ""),
                o.optString("comment", ""),
                o.optString("message", ""),
                o.optString("raw", ""),
                o.optDouble("lat", Double.NaN),
                o.optDouble("lon", Double.NaN),
                o.optBoolean("hasPosition", false));
    }
}
