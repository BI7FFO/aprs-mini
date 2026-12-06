package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

/** Single source of truth for persisted settings. */
public final class Prefs {

    public static final String FILE = "aprs_mini";

    public static final String CALLSIGN = "callsign";
    public static final String SSID = "ssid";
    public static final String SSID_TEXT = "ssid_text";
    public static final String ICON = "icon";
    public static final String DESTINATION = "destination";
    public static final String PATH = "path";
    public static final String Q_AUTO = "q_auto";
    public static final String Q_CONSTRUCT = "q_construct";
    public static final String COMMENT = "comment";
    public static final String LON_TEXT = "lon_text";
    public static final String LAT_TEXT = "lat_text";
    public static final String COORD = "coord";
    public static final String POS_MANUAL = "pos_manual";
    public static final String ALT = "alt";
    public static final String ALT_MANUAL = "alt_manual";
    public static final String SPEED_TEXT = "speed_text";
    public static final String SPEED_MANUAL = "speed_manual";
    public static final String COURSE_TEXT = "course_text";
    public static final String COURSE_MANUAL = "course_manual";
    public static final String ONLINE_ALT = "online_alt";
    public static final String SEND_ALT = "send_alt";
    public static final String SEND_MOTION = "send_motion";
    public static final String ALWAYS_LOCATION = "always_location";
    public static final String USE_NETWORK = "use_network";
    public static final String USE_AUDIO = "use_audio";
    public static final String AUDIO_PARSE = "audio_parse";
    public static final String PRE_CARRIER = "pre_carrier";
    public static final String MOTION_LAT = "motion_lat";
    public static final String MOTION_LON = "motion_lon";
    public static final String MOTION_TIME = "motion_time";
    public static final String MOTION_HEADING = "motion_heading";
    public static final String SERVER = "server";
    public static final String PORT = "port";
    public static final String FUZZY = "fuzzy";
    public static final String FUZZY_RADIUS = "fuzzy_radius";
    public static final String TIMER_ENABLED = "timer_enabled";
    public static final String INTERVAL = "interval";
    public static final String REDUCE = "reduce";
    public static final String SKIP_COUNT = "skip_count";
    public static final String THRESHOLD = "threshold";
    public static final String LAST_STATUS = "last_status";
    public static final String LAST_SENT_AT = "last_sent_at";
    public static final String LAST_SENT_LAT = "last_sent_lat";
    public static final String LAST_SENT_LON = "last_sent_lon";
    public static final String SKIPPED = "skipped";
    public static final String NEXT_SEND_AT = "next_send_at";
    public static final String ASKED_LOCATION = "asked_location";
    public static final String BG_ASKED = "bg_asked";

    public static final String DEF_SERVER = "rotate.aprs2.net";
    public static final String DEF_PORT = "14580";
    public static final String DEF_DESTINATION = "RSMINI";
    public static final String DEF_PATH = "TCPIP*";
    public static final String DEF_ICON = "/[";
    public static final String DEF_INTERVAL = "60";
    public static final String DEF_SKIP = "2";
    public static final String DEF_THRESHOLD = "50";
    public static final String DEF_RADIUS = "500";
    public static final String DEF_STATUS = "尚未发送。首次使用请先在“设置”中填写呼号。";

    private Prefs() {
    }

    public static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static String get(SharedPreferences p, String key, String def) {
        return p.getString(key, def);
    }

    public static void put(SharedPreferences p, String key, String value) {
        p.edit().putString(key, value).apply();
    }

    public static boolean getBool(SharedPreferences p, String key, boolean def) {
        return p.getBoolean(key, def);
    }

    public static void putBool(SharedPreferences p, String key, boolean value) {
        p.edit().putBoolean(key, value).apply();
    }

    public static int getInt(SharedPreferences p, String key, int def) {
        return p.getInt(key, def);
    }

    public static void putInt(SharedPreferences p, String key, int value) {
        p.edit().putInt(key, value).apply();
    }

    public static long getLong(SharedPreferences p, String key, long def) {
        return p.getLong(key, def);
    }

    public static void putLong(SharedPreferences p, String key, long value) {
        p.edit().putLong(key, value).apply();
    }

    public static void putDouble(SharedPreferences p, String key, double value) {
        p.edit().putString(key, Double.toString(value)).apply();
    }

    public static double getDouble(SharedPreferences p, String key, double def) {
        String v = p.getString(key, null);
        if (v == null) {
            return def;
        }
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static String callsign(SharedPreferences p) {
        return p.getString(CALLSIGN, "");
    }

    public static int ssid(SharedPreferences p) {
        return p.getInt(SSID, 5);
    }

    public static String ssidText(SharedPreferences p) {
        String value = p.getString(SSID_TEXT, null);
        if (value == null) {
            value = String.valueOf(p.getInt(SSID, 5));
            p.edit().putString(SSID_TEXT, value).apply();
        }
        return value;
    }

    public static String icon(SharedPreferences p) {
        return p.getString(ICON, DEF_ICON);
    }

    public static String destination(SharedPreferences p) {
        String value = p.getString(DESTINATION, DEF_DESTINATION);
        String trimmed = value == null ? "" : value.trim();
        // APRSMINI is 8 characters; APRSMI and APRSMINI were old defaults.
        if ("APRSMINI".equalsIgnoreCase(trimmed) || "APRSMI".equalsIgnoreCase(trimmed)) {
            p.edit().putString(DESTINATION, DEF_DESTINATION).apply();
            return DEF_DESTINATION;
        }
        return value;
    }

    public static String path(SharedPreferences p) {
        return p.getString(PATH, DEF_PATH);
    }

    public static boolean qAuto(SharedPreferences p) {
        return p.getBoolean(Q_AUTO, true);
    }

    public static String qConstruct(SharedPreferences p) {
        return p.getString(Q_CONSTRUCT, "qAC");
    }

    public static String comment(SharedPreferences p) {
        return p.getString(COMMENT, "");
    }

    public static String lonText(SharedPreferences p) {
        return p.getString(LON_TEXT, "");
    }

    public static String latText(SharedPreferences p) {
        return p.getString(LAT_TEXT, "");
    }

    public static String coord(SharedPreferences p) {
        return p.getString(COORD, "");
    }

    public static boolean posManual(SharedPreferences p) {
        return p.getBoolean(POS_MANUAL, false);
    }

    public static String alt(SharedPreferences p) {
        return p.getString(ALT, "");
    }

    public static boolean altManual(SharedPreferences p) {
        return p.getBoolean(ALT_MANUAL, false);
    }

    public static String speedText(SharedPreferences p) {
        return p.getString(SPEED_TEXT, "");
    }

    public static boolean speedManual(SharedPreferences p) {
        return p.getBoolean(SPEED_MANUAL, false);
    }

    public static String courseText(SharedPreferences p) {
        return p.getString(COURSE_TEXT, "");
    }

    public static boolean courseManual(SharedPreferences p) {
        return p.getBoolean(COURSE_MANUAL, false);
    }

    public static boolean onlineAltitude(SharedPreferences p) {
        return p.getBoolean(ONLINE_ALT, true);
    }

    public static boolean sendAltitude(SharedPreferences p) {
        return p.getBoolean(SEND_ALT, true);
    }

    public static boolean sendMotion(SharedPreferences p) {
        return p.getBoolean(SEND_MOTION, true);
    }

    public static boolean alwaysLocation(SharedPreferences p) {
        return p.getBoolean(ALWAYS_LOCATION, false);
    }

    public static boolean useNetwork(SharedPreferences p) {
        return p.getBoolean(USE_NETWORK, false);
    }

    public static boolean useAudio(SharedPreferences p) {
        return p.getBoolean(USE_AUDIO, true);
    }

    public static boolean audioParse(SharedPreferences p) {
        return p.getBoolean(AUDIO_PARSE, false);
    }

    public static String preCarrier(SharedPreferences p) {
        return p.getString(PRE_CARRIER, "300");
    }

    public static String server(SharedPreferences p) {
        return p.getString(SERVER, DEF_SERVER);
    }

    public static String port(SharedPreferences p) {
        return p.getString(PORT, DEF_PORT);
    }

    public static boolean fuzzy(SharedPreferences p) {
        return p.getBoolean(FUZZY, false);
    }

    public static String fuzzyRadius(SharedPreferences p) {
        return p.getString(FUZZY_RADIUS, DEF_RADIUS);
    }

    public static boolean timerEnabled(SharedPreferences p) {
        return p.getBoolean(TIMER_ENABLED, false);
    }

    public static String interval(SharedPreferences p) {
        return p.getString(INTERVAL, DEF_INTERVAL);
    }

    public static boolean reduce(SharedPreferences p) {
        return p.getBoolean(REDUCE, false);
    }

    public static String skipCount(SharedPreferences p) {
        return p.getString(SKIP_COUNT, DEF_SKIP);
    }

    public static String threshold(SharedPreferences p) {
        return p.getString(THRESHOLD, DEF_THRESHOLD);
    }

    public static String lastStatus(SharedPreferences p) {
        return p.getString(LAST_STATUS, DEF_STATUS);
    }

    public static void setLastStatus(SharedPreferences p, String s) {
        p.edit().putString(LAST_STATUS, s).apply();
    }

    public static void clearLastSent(SharedPreferences p) {
        p.edit()
                .remove(LAST_SENT_LAT)
                .remove(LAST_SENT_LON)
                .remove(LAST_SENT_AT)
                .putInt(SKIPPED, 0)
                .apply();
    }

    public static boolean hasLastSent(SharedPreferences p) {
        return p.contains(LAST_SENT_LAT) && p.contains(LAST_SENT_LON);
    }

    public static double lastSentLat(SharedPreferences p) {
        return getDouble(p, LAST_SENT_LAT, Double.NaN);
    }

    public static double lastSentLon(SharedPreferences p) {
        return getDouble(p, LAST_SENT_LON, Double.NaN);
    }

    public static void setLastSent(SharedPreferences p, double lat, double lon, long at) {
        p.edit()
                .putString(LAST_SENT_LAT, Double.toString(lat))
                .putString(LAST_SENT_LON, Double.toString(lon))
                .putLong(LAST_SENT_AT, at)
                .putInt(SKIPPED, 0)
                .apply();
    }
}
