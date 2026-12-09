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
    /** Voice frequency reported with AFRS at the start of the beacon comment. */
    public static final String FREQUENCY = "frequency";
    /** Optional AFRS CTCSS tone (Hz) for that frequency. */
    public static final String TONE = "tone";
    /** Lower-case t in the AFRS tone, i.e. narrow modulation. */
    public static final String TONE_NARROW = "tone_narrow";
    /** The tone field carries a DCS code (Dnnn) instead of a CTCSS tone. */
    public static final String TONE_DCS = "tone_dcs";
    /** Inverted DCS polarity, written as a trailing "I" (extension, not in AFRS). */
    public static final String TONE_INVERT = "tone_invert";
    /** Optional AFRS repeater offset for that frequency. */
    public static final String OFFSET = "offset";
    /** Optional AFRS nominal coverage radius ("R25k"). */
    public static final String RANGE = "range";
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
    public static final String EXHAUSTIVE = "exhaustive_decode";
    /** Keep iGate enabled across a cold start (always-on stations only). */
    public static final String IGATE_REMEMBER = "igate_remember";
    /** Keep the beacon timer enabled across a cold start. */
    public static final String TIMER_REMEMBER = "timer_remember";
    /** Set when the user swipes the app away; blocks watchdog resurrection. */
    public static final String SUSPENDED = "services_suspended";
    public static final String SQUELCH = "squelch";
    public static final String MSG_DRAFT_TO = "msg_draft_to";
    public static final String MSG_DRAFT_TEXT = "msg_draft_text";
    public static final String PRE_CARRIER = "pre_carrier";
    public static final String MSG_DELAY_ENABLED = "msg_delay_enabled";
    public static final String MSG_DELAY_SECONDS = "msg_delay_seconds";
    public static final String MSG_RETRY_ENABLED = "msg_retry_enabled";
    public static final String MSG_RETRY_WAIT_SECONDS = "msg_retry_wait_seconds";
    public static final String MSG_RETRY_ATTEMPTS = "msg_retry_attempts";
    public static final String SEND_ACK_ENABLED = "send_ack_enabled";
    public static final String AUTO_REPLY_ENABLED = "auto_reply_enabled";
    public static final String AUTO_REPLY_TEXT = "auto_reply_text";
    public static final String AUTO_REPLY_DELAY_SECONDS = "auto_reply_delay_seconds";
    public static final String MSG_NOTIFY_ENABLED = "msg_notify_enabled";
    public static final String PARSE_ONLY_OWN_MESSAGES = "parse_only_own_messages";
    public static final String IGATE_ENABLED = "igate_enabled";
    public static final String IGATE_COOLDOWN_SECONDS = "igate_cooldown_seconds";
    public static final String IGATE_INTERVAL = "igate_interval";
    public static final String IGATE_RF_TX = "igate_rf_tx";
    public static final String IGATE_MAX_HOPS = "igate_max_hops";
    public static final String IGATE_FILTER_KM = "igate_filter_km";
    public static final String IGATE_GLOBAL_INTERVAL = "igate_global_interval";
    public static final String IGATE_WHITELIST = "igate_whitelist";
    public static final String IGATE_BLACKLIST = "igate_blacklist";
    public static final String IGATE_GATE_PATH = "igate_gate_path";
    public static final String IGATE_BEACON_AUDIO = "igate_beacon_audio";
    public static final String REMOTE_TARGET = "remote_target";
    public static final String REMOTE_PAUSE_CODE = "remote_pause_code";
    public static final String REMOTE_RESUME_CODE = "remote_resume_code";
    public static final String IGATE_PAUSED = "igate_paused";
    public static final String REMOTE_ENABLED = "remote_enabled";
    public static final String IGATE_SNAPSHOT_VALID = "igate_snapshot_valid";
    public static final String IGATE_SNAP_SSID = "igate_snap_ssid";
    public static final String IGATE_SNAP_ICON = "igate_snap_icon";
    public static final String IGATE_SNAP_FUZZY = "igate_snap_fuzzy";
    public static final String IGATE_SNAP_USE_NETWORK = "igate_snap_use_network";
    public static final String IGATE_SNAP_USE_AUDIO = "igate_snap_use_audio";
    public static final String IGATE_SNAP_AUDIO_PARSE = "igate_snap_audio_parse";
    public static final String IGATE_SNAP_POS_MANUAL = "igate_snap_pos_manual";
    public static final String IGATE_SNAP_LON = "igate_snap_lon";
    public static final String IGATE_SNAP_LAT = "igate_snap_lat";
    public static final String IGATE_SNAP_TIMER = "igate_snap_timer";
    public static final String IGATE_SNAP_INTERVAL = "igate_snap_interval";
    public static final String IGATE_SNAP_REDUCE = "igate_snap_reduce";
    public static final String IGATE_SNAP_SKIP = "igate_snap_skip";
    public static final String IGATE_SNAP_THRESHOLD = "igate_snap_threshold";
    public static final String IGATE_COMMENT = "igate_comment";
    public static final String IGATE_LEGAL_CONFIRMED = "igate_legal_confirmed";
    public static final String BARO_ALT_OFFSET = "baro_alt_offset";
    public static final String BARO_KNOWN_ALT = "baro_known_alt";
    public static final String GPS_GEOID_OFFSET = "gps_geoid_offset";
    public static final String GPS_GEOID_KNOWN_ALT = "gps_geoid_known_alt";
    /** True when the platform reports GPS altitude as an ellipsoidal height. */
    public static final String GPS_ELLIPSOID = "gps_ellipsoid";
    public static final String MOTION_LAT = "motion_lat";
    public static final String MOTION_LON = "motion_lon";
    public static final String MOTION_TIME = "motion_time";
    public static final String MOTION_HEADING = "motion_heading";
    public static final String COMPASS_OFFSET = "compass_offset";
    public static final String COMPASS_OFFSET_VERSION = "compass_offset_version";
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
    public static final String LAST_MSG_TO = "last_msg_to";
    public static final String LAST_MSG_TEXT = "last_msg_text";
    public static final String LAST_MSG_ID = "last_msg_id";
    public static final String LAST_MSG_ACK = "last_msg_ack";
    public static final String LAST_SENT_AT = "last_sent_at";
    public static final String LAST_SENT_LAT = "last_sent_lat";
    public static final String LAST_SENT_LON = "last_sent_lon";
    public static final String SKIPPED = "skipped";
    public static final String NEXT_SEND_AT = "next_send_at";
    public static final String ASKED_LOCATION = "asked_location";
    public static final String BG_ASKED = "bg_asked";
    public static final String STORAGE_ASKED = "storage_asked";

    public static final String DEF_SERVER = "rotate.aprs2.net";
    public static final String DEF_PORT = "14580";
    public static final String DEF_DESTINATION = "RSMINI";
    public static final String DEF_PATH = "TCPIP*";
    public static final String DEF_ICON = "/[";
    public static final String DEF_INTERVAL = "60";
    public static final String DEF_MSG_DELAY_SECONDS = "10";
    public static final String DEF_MSG_RETRY_WAIT_SECONDS = "30";
    public static final String DEF_MSG_RETRY_ATTEMPTS = "5";
    public static final String DEF_AUTO_REPLY_DELAY_SECONDS = "0";
    public static final String DEF_IGATE_COOLDOWN_SECONDS = "30";
    public static final String DEF_IGATE_INTERVAL = "60";
    public static final String DEF_SKIP = "2";
    public static final String DEF_THRESHOLD = "50";
    public static final String DEF_RADIUS = "500";
    public static final String DEF_STATUS = "尚未发送。首次使用请先在“设置”中填写呼号。";

    /** Root keep-alive: remembered grant, per-install kick token, last apply. */
    public static final String ROOT_GRANTED = "root_granted";
    public static final String ROOT_TOKEN = "root_token";
    public static final String ROOT_LAST_APPLY = "root_last_apply";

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

    public static void putFloat(SharedPreferences p, String key, float value) {
        p.edit().putFloat(key, value).apply();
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

    public static String frequency(SharedPreferences p) {
        return p.getString(FREQUENCY, "");
    }

    public static String tone(SharedPreferences p) {
        return p.getString(TONE, "");
    }

    public static String offset(SharedPreferences p) {
        return p.getString(OFFSET, "");
    }

    public static boolean toneNarrow(SharedPreferences p) {
        return p.getBoolean(TONE_NARROW, false);
    }

    public static boolean toneDcs(SharedPreferences p) {
        return p.getBoolean(TONE_DCS, false);
    }

    public static boolean toneInvert(SharedPreferences p) {
        return p.getBoolean(TONE_INVERT, false);
    }

    public static String range(SharedPreferences p) {
        return p.getString(RANGE, "");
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

    /** Exhaustive decoder: slower, but tolerates mic-level distortion better. */
    public static boolean exhaustive(SharedPreferences p) {
        return p.getBoolean(EXHAUSTIVE, false);
    }

    /** Decode threshold on the 0..1 microphone level scale (squelch). */
    public static float squelch(SharedPreferences p) {
        float value = p.getFloat(SQUELCH, LevelMeterView.DECODE_THRESHOLD);
        return LevelMeterView.clampThreshold(value);
    }

    public static void setSquelch(SharedPreferences p, float value) {
        putFloat(p, SQUELCH, LevelMeterView.clampThreshold(value));
    }

    /** Draft kept when a pending message is withdrawn by leaving the app. */
    public static String messageDraftTo(SharedPreferences p) {
        return p.getString(MSG_DRAFT_TO, "");
    }

    public static String messageDraftText(SharedPreferences p) {
        return p.getString(MSG_DRAFT_TEXT, "");
    }

    public static void stashMessageDraft(SharedPreferences p, String to, String text) {
        p.edit()
                .putString(MSG_DRAFT_TO, to == null ? "" : to)
                .putString(MSG_DRAFT_TEXT, text == null ? "" : text)
                .apply();
    }

    public static void clearMessageDraft(SharedPreferences p) {
        p.edit().remove(MSG_DRAFT_TO).remove(MSG_DRAFT_TEXT).apply();
    }

    public static boolean msgDelayEnabled(SharedPreferences p) {
        return p.getBoolean(MSG_DELAY_ENABLED, true);
    }

    public static int msgDelaySeconds(SharedPreferences p) {
        try {
            int value = Integer.parseInt(p.getString(MSG_DELAY_SECONDS,
                    DEF_MSG_DELAY_SECONDS).trim());
            return Math.max(1, value);
        } catch (NumberFormatException e) {
            return 10;
        }
    }
    public static boolean msgRetryEnabled(SharedPreferences p) {
        return p.getBoolean(MSG_RETRY_ENABLED, true);
    }

    public static int msgRetryWaitSeconds(SharedPreferences p) {
        try {
            int value = Integer.parseInt(p.getString(MSG_RETRY_WAIT_SECONDS,
                    DEF_MSG_RETRY_WAIT_SECONDS).trim());
            return Math.max(5, Math.min(600, value));
        } catch (NumberFormatException e) {
            return 30;
        }
    }

    public static int msgRetryAttempts(SharedPreferences p) {
        String raw = p.getString(MSG_RETRY_ATTEMPTS, DEF_MSG_RETRY_ATTEMPTS);
        if (raw == null || raw.trim().isEmpty()) {
            return 5;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            return Math.max(1, Math.min(8, value));
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    public static boolean sendAckEnabled(SharedPreferences p) {
        return p.getBoolean(SEND_ACK_ENABLED, true);
    }

    public static boolean autoReplyEnabled(SharedPreferences p) {
        return p.getBoolean(AUTO_REPLY_ENABLED, false);
    }

    public static String autoReplyText(SharedPreferences p) {
        return p.getString(AUTO_REPLY_TEXT, "");
    }

    public static boolean msgNotifyEnabled(SharedPreferences p) {
        return p.getBoolean(MSG_NOTIFY_ENABLED, true);
    }

    public static boolean parseOnlyOwnMessagesEnabled(SharedPreferences p) {
        return p.getBoolean(PARSE_ONLY_OWN_MESSAGES, false);
    }

    public static String igateComment(SharedPreferences p) {
        return p.getString(IGATE_COMMENT, "");
    }

    public static boolean igateBeaconMode(SharedPreferences p) {
        return igateEnabled(p)
                && useNetwork(p)
                && "10".equals(AprsPacket.normalizeSsid(ssidText(p)))
                && "/r".equals(icon(p));
    }

    public static String beaconComment(SharedPreferences p) {
        return igateBeaconMode(p) ? igateComment(p) : comment(p);
    }

    public static boolean gpsEllipsoid(SharedPreferences p) {
        return p.getBoolean(GPS_ELLIPSOID, false);
    }

    public static boolean igateLegalConfirmed(SharedPreferences p) {
        return p.getBoolean(IGATE_LEGAL_CONFIRMED, false);
    }

    public static boolean igateEnabled(SharedPreferences p) {
        return p.getBoolean(IGATE_ENABLED, false);
    }

    /** Always-on stations may keep iGate enabled across a cold start. */
    public static boolean igateRemember(SharedPreferences p) {
        return p.getBoolean(IGATE_REMEMBER, false);
    }

    public static String igateInterval(SharedPreferences p) {
        return p.getString(IGATE_INTERVAL, DEF_IGATE_INTERVAL);
    }

    public static boolean igateRfTx(SharedPreferences p) {
        return p.getBoolean(IGATE_RF_TX, true);
    }

    public static String igateMaxHops(SharedPreferences p) {
        return p.getString(IGATE_MAX_HOPS, "");
    }

    public static String igateFilterKm(SharedPreferences p) {
        return p.getString(IGATE_FILTER_KM, "50");
    }

    public static String igateGlobalInterval(SharedPreferences p) {
        return p.getString(IGATE_GLOBAL_INTERVAL, "");
    }

    public static boolean igateWhitelist(SharedPreferences p) {
        return p.getBoolean(IGATE_WHITELIST, false);
    }

    public static boolean igateBlacklist(SharedPreferences p) {
        return p.getBoolean(IGATE_BLACKLIST, false);
    }

    public static boolean igateGatePath(SharedPreferences p) {
        return p.getBoolean(IGATE_GATE_PATH, false);
    }

    public static boolean igateBeaconAudio(SharedPreferences p) {
        return p.getBoolean(IGATE_BEACON_AUDIO, false);
    }

    public static String remoteTarget(SharedPreferences p) {
        return p.getString(REMOTE_TARGET, "");
    }

    public static String remotePauseCode(SharedPreferences p) {
        return p.getString(REMOTE_PAUSE_CODE, "");
    }

    public static String remoteResumeCode(SharedPreferences p) {
        return p.getString(REMOTE_RESUME_CODE, "");
    }

    public static boolean igatePaused(SharedPreferences p) {
        return p.getBoolean(IGATE_PAUSED, false);
    }

    public static boolean remoteEnabled(SharedPreferences p) {
        return p.getBoolean(REMOTE_ENABLED, true);
    }

    public static int igateCooldownSeconds(SharedPreferences p) {
        try {
            int value = Integer.parseInt(p.getString(
                    IGATE_COOLDOWN_SECONDS, DEF_IGATE_COOLDOWN_SECONDS).trim());
            return Math.max(0, Math.min(300, value));
        } catch (NumberFormatException e) {
            return 30;
        }
    }

    public static int autoReplyDelaySeconds(SharedPreferences p) {
        try {
            int value = Integer.parseInt(p.getString(
                    AUTO_REPLY_DELAY_SECONDS, DEF_AUTO_REPLY_DELAY_SECONDS).trim());
            return Math.max(0, Math.min(60, value));
        } catch (NumberFormatException e) {
            return 0;
        }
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

    /** Keep the beacon timer running across a cold start. */
    public static boolean timerRemember(SharedPreferences p) {
        return p.getBoolean(TIMER_REMEMBER, false);
    }

    /** True while the user has swiped the app away and services must stay down. */
    public static boolean servicesSuspended(SharedPreferences p) {
        return p.getBoolean(SUSPENDED, false);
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

    public static String lastMessageTo(SharedPreferences p) {
        return p.getString(LAST_MSG_TO, "");
    }

    public static String lastMessageText(SharedPreferences p) {
        return p.getString(LAST_MSG_TEXT, "");
    }

    public static String lastMessageId(SharedPreferences p) {
        return p.getString(LAST_MSG_ID, "");
    }

    public static boolean lastMessageAcked(SharedPreferences p) {
        return p.getBoolean(LAST_MSG_ACK, false);
    }

    public static void setLastMessage(SharedPreferences p, String to, String text, String id) {
        p.edit()
                .putString(LAST_MSG_TO, to)
                .putString(LAST_MSG_TEXT, text)
                .putString(LAST_MSG_ID, id)
                .putBoolean(LAST_MSG_ACK, false)
                .apply();
    }

    public static void setLastMessageAcked(SharedPreferences p) {
        p.edit().putBoolean(LAST_MSG_ACK, true).apply();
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
