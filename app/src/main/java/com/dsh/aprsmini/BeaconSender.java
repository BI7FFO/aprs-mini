package com.dsh.aprsmini;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Shared manual/timer beacon pipeline. */
public final class BeaconSender {

    private static final String TAG = "AprsMini";
    public static final String ACTION_RESULT = "com.dsh.aprsmini.SEND_RESULT";
    public static final String EXTRA_OK = "ok";
    public static final String EXTRA_SKIPPED = "skipped";
    public static final String EXTRA_TIMER = "timer";
    public static final String EXTRA_MESSAGE = "message";
    public static final String EXTRA_PACKET = "packet";
    public static final String EXTRA_COORD = "coord";
    public static final String EXTRA_ALT = "alt";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aprs-beacon");
        t.setDaemon(false);
        return t;
    });
    private static final AtomicBoolean BUSY = new AtomicBoolean(false);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private BeaconSender() {
    }

    public interface Callback {
        void onResult(Result result);
    }

    public interface TestCallback {
        void onResult(boolean ok, String message);
    }

    public static final class Result {
        public final boolean ok;
        public final boolean skipped;
        public final boolean timer;
        public final String message;
        public final String packet;
        public final String coordText;
        public final String altText;
        public final double lat;
        public final double lon;
        public final double distanceMeters;
        public final int skippedCount;
        public final int skipLimit;

        Result(boolean ok, boolean skipped, boolean timer, String message, String packet,
               String coordText, String altText, double lat, double lon, double distanceMeters,
               int skippedCount, int skipLimit) {
            this.ok = ok;
            this.skipped = skipped;
            this.timer = timer;
            this.message = message;
            this.packet = packet;
            this.coordText = coordText;
            this.altText = altText;
            this.lat = lat;
            this.lon = lon;
            this.distanceMeters = distanceMeters;
            this.skippedCount = skippedCount;
            this.skipLimit = skipLimit;
        }
    }

    public static final class Config {
        public String callsign;
        public String ssid;
        public String source;
        public String icon;
        public String destination;
        public String path;
        public boolean qAuto;
        public String qConstruct;
        public String qConstructNormalized;
        public String comment;
        public String lonText;
        public String latText;
        public boolean posManual;
        public double manualLat;
        public double manualLon;
        public String altText;
        public boolean altManual;
        public double manualAlt;
        public String speedText;
        public boolean speedManual;
        public double manualSpeedKmh;
        public String courseText;
        public boolean courseManual;
        public double manualCourse;
        /**
         * True when the shared altitude/motion toggle has put both speed and
         * course in manual mode. This decides whether a location is needed at
         * all; the per-field flags above only decide what value to send.
         */
        public boolean motionManual;
        public boolean onlineAltitude;
        public boolean sendAltitude;
        public boolean sendMotion;
        public boolean useNetwork;
        public boolean useAudio;
        public int preCarrierMs;
        public String server;
        public int port;
        public boolean fuzzy;
        public double fuzzyRadius;
        public boolean reduce;
        public int skipCount;
        public double threshold;
        public String identityError;
        public String positionError;

        public static Config load(Context context) {
            SharedPreferences p = Prefs.sp(context);
            Config c = new Config();
            c.callsign = AprsPacket.normalizeCallsign(Prefs.callsign(p));
            c.ssid = AprsPacket.normalizeSsid(Prefs.ssidText(p));
            c.source = AprsPacket.source(c.callsign, c.ssid);
            c.icon = Prefs.icon(p);
            c.destination = AprsPacket.normalizeDestination(Prefs.destination(p));
            String normalizedPath = AprsPacket.normalizePath(Prefs.path(p));
            c.path = normalizedPath == null ? Prefs.path(p).trim() : normalizedPath;
            c.qAuto = Prefs.qAuto(p);
            c.qConstruct = Prefs.qConstruct(p).trim();
            c.qConstructNormalized = AprsPacket.normalizeQConstruct(c.qConstruct);
            // The AFRS frequency, tone, offset and range, when configured, are the
            // first bytes of the comment so that QSY-capable radios can tune
            // straight to the repeater.
            c.comment = AprsPacket.commentWithFrequency(Prefs.frequency(p),
                    Prefs.tone(p), Prefs.toneNarrow(p), Prefs.toneDcs(p), Prefs.toneInvert(p),
                    Prefs.offset(p), Prefs.range(p), Prefs.beaconComment(p));
            c.lonText = Prefs.lonText(p);
            c.latText = Prefs.latText(p);
            c.posManual = Prefs.posManual(p);
            double[] coords = AprsPacket.parsePositionDms(c.lonText, c.latText);
            if (coords == null) {
                c.manualLat = Double.NaN;
                c.manualLon = Double.NaN;
            } else {
                c.manualLat = coords[0];
                c.manualLon = coords[1];
            }
            c.altText = Prefs.alt(p).trim();
            c.altManual = Prefs.altManual(p);
            Double manualAlt = AprsPacket.parseAltitude(c.altText);
            c.manualAlt = manualAlt == null ? Double.NaN : manualAlt;
            c.speedText = Prefs.speedText(p).trim();
            c.speedManual = Prefs.speedManual(p) && !c.speedText.isEmpty();
            c.manualSpeedKmh = parseDoubleOrNaN(c.speedText);
            c.courseText = Prefs.courseText(p).trim();
            c.courseManual = Prefs.courseManual(p) && !c.courseText.isEmpty();
            c.manualCourse = parseDoubleOrNaN(c.courseText);
            c.motionManual = Prefs.speedManual(p) && Prefs.courseManual(p);
            c.onlineAltitude = Prefs.onlineAltitude(p);
            c.sendAltitude = Prefs.sendAltitude(p);
            c.sendMotion = Prefs.sendMotion(p) && !Prefs.igateBeaconMode(p);
            c.useNetwork = Prefs.useNetwork(p);
            c.useAudio = Prefs.useAudio(p);
            if (Prefs.igateEnabled(p) && !Prefs.igateBeaconAudio(p)) {
                c.useAudio = false;
            }
            if (!AprsPacket.isAudioCompatibleSsid(c.ssid)) {
                c.useAudio = false;
                c.useNetwork = true;
            } else if (!c.useNetwork && !c.useAudio) {
                c.useAudio = true;
            }
            int preCarrier;
            try {
                preCarrier = Integer.parseInt(Prefs.preCarrier(p).trim());
            } catch (NumberFormatException e) {
                preCarrier = 300;
            }
            c.preCarrierMs = Math.max(0, Math.min(900, preCarrier));
            c.server = Prefs.server(p).trim();
            try {
                c.port = Integer.parseInt(Prefs.port(p).trim());
            } catch (NumberFormatException e) {
                c.port = -1;
            }
            c.fuzzy = Prefs.fuzzy(p);
            try {
                c.fuzzyRadius = Double.parseDouble(Prefs.fuzzyRadius(p).trim());
            } catch (NumberFormatException e) {
                c.fuzzyRadius = 500;
            }
            if (Double.isNaN(c.fuzzyRadius) || c.fuzzyRadius < 1) {
                c.fuzzyRadius = 1;
            }
            if (c.fuzzyRadius > 100000) {
                c.fuzzyRadius = 100000;
            }
            c.reduce = Prefs.reduce(p);
            try {
                c.skipCount = Integer.parseInt(Prefs.skipCount(p).trim());
            } catch (NumberFormatException e) {
                c.skipCount = 2;
            }
            c.skipCount = Math.max(0, Math.min(999, c.skipCount));
            try {
                c.threshold = Double.parseDouble(Prefs.threshold(p).trim());
            } catch (NumberFormatException e) {
                c.threshold = 50;
            }
            if (Double.isNaN(c.threshold) || c.threshold < 1) {
                c.threshold = 1;
            }
            if (c.threshold > 500) {
                c.threshold = 500;
            }

            if (!AprsPacket.isValidCallsign(c.callsign)) {
                c.identityError = "呼号格式不正确：只填字母和数字，1–7 个字符";
            } else if (!AprsPacket.isValidSource(c.callsign, c.ssid)) {
                c.identityError = "呼号或 SSID 格式不正确（SSID 最长 2 位，总长不超过 9）";
            } else if (!AprsPacket.isValidDestination(c.destination)) {
                c.identityError = "目标呼号（TOCALL）格式不正确：1–6 个字母或数字";
            } else if (normalizedPath == null) {
                c.identityError = "传递路径格式不正确：每段最多 9 个字符，用逗号分隔";
            } else if (!c.qAuto && c.qConstructNormalized == null) {
                c.identityError = "手动 q 构造无效，请从预设列表重新选择";
            } else if (c.useNetwork && c.server.isEmpty()) {
                c.identityError = "APRS-IS 服务器不能为空";
            } else if (c.useNetwork && (c.port < 1 || c.port > 65535)) {
                c.identityError = "APRS-IS 端口无效";
            } else {
                c.identityError = null;
            }

            if (c.posManual && coords == null) {
                c.positionError = "手动坐标格式不正确：经度/纬度需填写度分秒或十进制度";
            } else if (c.altManual && !c.altText.isEmpty() && manualAlt == null) {
                c.positionError = "海拔无效，范围 -500–30000 m";
            } else if (c.speedManual && !c.speedText.isEmpty()
                    && (Double.isNaN(c.manualSpeedKmh)
                    || c.manualSpeedKmh < 0 || c.manualSpeedKmh > 2000)) {
                c.positionError = "手动速度需为 0–2000 km/h";
            } else if (c.courseManual && !c.courseText.isEmpty()
                    && (Double.isNaN(c.manualCourse)
                    || c.manualCourse < 0 || c.manualCourse > 360)) {
                c.positionError = "手动方向需为 0–360°";
            } else {
                c.positionError = null;
            }
            if (c.identityError == null && !c.qAuto) {
                c.path = AprsPacket.applyQConstruct(normalizedPath,
                        c.qConstructNormalized, c.source);
            }
            return c;
        }

        public String validateForSend() {
            if (!useNetwork && !useAudio) {
                return "使用方式至少选择网络或音频";
            }
            if (identityError != null) {
                return identityError;
            }
            if (positionError != null) {
                return positionError;
            }
            return null;
        }

        public String validateForMessage() {
            return identityError;
        }

        public String validateForTest() {
            if (!useNetwork) {
                return "使用方式未启用网络";
            }
            return identityError;
        }

        public char tableChar() {
            if (icon != null && icon.length() >= 2) {
                char t = icon.charAt(0);
                if (t == '/' || t == '\\') {
                    return t;
                }
            }
            return '/';
        }

        public char symbolChar() {
            if (icon != null && icon.length() >= 2) {
                return icon.charAt(1);
            }
            return '>';
        }

        public String positionDisplay() {
            if (lonText == null && latText == null) {
                return "";
            }
            String lon = lonText == null ? "" : lonText.trim();
            String lat = latText == null ? "" : latText.trim();
            return (lon + "  " + lat).trim();
        }
    }

    private static double parseDoubleOrNaN(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Double.NaN;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static String formatSpeedKmh(double metersPerSecond) {
        double kmh = metersPerSecond * 3.6;
        if (Math.abs(kmh - Math.rint(kmh)) < 0.05) {
            return String.valueOf(Math.round(kmh));
        }
        return String.format(Locale.US, "%.1f", kmh);
    }

    private static String formatCourse(double bearing) {
        int course = Math.round((float) bearing) % 360;
        if (course < 0) {
            course += 360;
        }
        return String.valueOf(course);
    }

    private static String formatAltitude(double altitude) {
        if (Math.abs(altitude - Math.rint(altitude)) < 0.05) {
            return String.valueOf(Math.round(altitude));
        }
        return String.format(Locale.US, "%.1f", altitude);
    }

    public static boolean isBusy() {
        return BUSY.get();
    }

    public static void send(Context context, boolean timer, Callback callback) {
        if (!BUSY.compareAndSet(false, true)) {
            Result busy = new Result(false, false, timer, "上一次发送还在进行，请稍候",
                    "", "", "", Double.NaN, Double.NaN, 0, 0, 0);
            post(callback, busy);
            return;
        }
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            Result result;
            try {
                result = doSend(app, timer);
            } catch (Throwable t) {
                Log.e(TAG, "beacon failed", t);
                String time = timeNow();
                String msg = "发送失败 " + time + "：" + safe(t);
                Prefs.setLastStatus(Prefs.sp(app), msg);
                result = new Result(false, false, timer, msg, "", "", "",
                        Double.NaN, Double.NaN, 0, 0, 0);
            } finally {
                BUSY.set(false);
            }
            broadcast(app, result);
            post(callback, result);
        });
    }

    public static void testConnection(Context context, TestCallback callback) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            Config cfg = Config.load(app);
            String error = cfg.validateForTest();
            if (error != null) {
                postTest(callback, false, error);
                return;
            }
            int passcode = AprsPacket.passcode(cfg.callsign);
            try {
                AprsClient.testLogin(cfg.server, cfg.port, cfg.source, passcode);
                postTest(callback, true, "连接成功，APRS-IS 已验证 " + cfg.source);
            } catch (AprsClient.AprsException e) {
                postTest(callback, false, e.getMessage());
            } catch (Throwable t) {
                postTest(callback, false, "连接失败：" + safe(t));
            }
        });
    }

    private static Result doSend(Context context, boolean timer) {
        SharedPreferences p = Prefs.sp(context);
        Config cfg = Config.load(context);
        String validation = cfg.validateForSend();
        String time = timeNow();
        if (validation != null) {
            String msg = "发送取消 " + time + "：" + validation;
            Prefs.setLastStatus(p, msg);
            return new Result(false, false, timer, msg, "", "", "",
                    Double.NaN, Double.NaN, 0, 0, 0);
        }

        LocationHelper.Fix fix = null;
        String locationError = "未取得新定位";
        boolean needAltitude = cfg.sendAltitude && !cfg.altManual;
        boolean needMotion = cfg.sendMotion && !cfg.motionManual;
        if (Prefs.alwaysLocation(p)) {
            fix = LocationHelper.freshLiveFix(15000L);
        }
        if (fix == null && (!cfg.posManual || needAltitude || needMotion)) {
            String[] errorHolder = new String[1];
            fix = LocationHelper.acquireBlocking(context, LocationHelper.DEFAULT_TIMEOUT_MS,
                    cfg.sendAltitude, cfg.sendMotion, errorHolder);
            if (errorHolder[0] != null && !errorHolder[0].trim().isEmpty()) {
                locationError = errorHolder[0];
            }
        }
        if (fix == null && !cfg.posManual) {
            String msg = "发送取消 " + time + "：定位失败（" + locationError + "），未发送";
            Prefs.setLastStatus(p, msg);
            return new Result(false, false, timer, msg, "", "", "",
                    Double.NaN, Double.NaN, 0, 0, 0);
        }

        double lat;
        double lon;
        if (cfg.posManual) {
            if (Double.isNaN(cfg.manualLat) || Double.isNaN(cfg.manualLon)) {
                String msg = "发送取消 " + time + "：" + (cfg.positionError == null
                        ? "手动坐标无效" : cfg.positionError);
                Prefs.setLastStatus(p, msg);
                return new Result(false, false, timer, msg, "", "", "",
                        Double.NaN, Double.NaN, 0, 0, 0);
            }
            lat = cfg.manualLat;
            lon = cfg.manualLon;
        } else {
            if (fix == null) {
                String msg = "发送取消 " + time + "：定位失败，未发送";
                Prefs.setLastStatus(p, msg);
                return new Result(false, false, timer, msg, "", "", "",
                        Double.NaN, Double.NaN, 0, 0, 0);
            }
            lat = fix.lat;
            lon = fix.lon;
        }

        int skipped = p.getInt(Prefs.SKIPPED, 0);
        double distance = 0;
        if (timer && cfg.reduce && Prefs.hasLastSent(p)) {
            double lastLat = Prefs.lastSentLat(p);
            double lastLon = Prefs.lastSentLon(p);
            if (!Double.isNaN(lastLat) && !Double.isNaN(lastLon)) {
                distance = AprsPacket.distanceMeters(lat, lon, lastLat, lastLon);
                if (distance < cfg.threshold && skipped < cfg.skipCount) {
                    int nextSkipped = skipped + 1;
                    p.edit().putInt(Prefs.SKIPPED, nextSkipped).apply();
                    String msg = String.format(Locale.CHINA,
                            "定时跳过 %d/%d %s：距上次实际发送 %.0f m，小于 %.0f m",
                            nextSkipped, cfg.skipCount, time, distance, cfg.threshold);
                    Prefs.setLastStatus(p, msg);
                    return new Result(false, true, true, msg, "", cfg.positionDisplay(),
                            cfg.altText, lat, lon, distance, nextSkipped, cfg.skipCount);
                }
            }
        }

        double packetLat = lat;
        double packetLon = lon;
        if (cfg.fuzzy) {
            double[] fuzzed = AprsPacket.jitter(lat, lon, cfg.fuzzyRadius);
            packetLat = fuzzed[0];
            packetLon = fuzzed[1];
        }

        double altitude = Double.NaN;
        String altitudeSource = null;
        if (cfg.sendAltitude) {
            if (cfg.altManual) {
                if (!cfg.altText.isEmpty()) {
                    altitude = cfg.manualAlt;
                    altitudeSource = "手动";
                }
            } else if (fix != null && fix.hasAltitude()) {
                altitude = fix.altitude;
                altitudeSource = fix.altitudeSource;
            }
            if (Double.isNaN(altitude) && !cfg.altManual && cfg.onlineAltitude) {
                Double online = ElevationClient.lookup(packetLat, packetLon);
                if (online != null) {
                    altitude = online;
                    altitudeSource = "在线";
                }
            }
        }

        double speedKmh = Double.NaN;
        double courseDegrees = Double.NaN;
        if (cfg.sendMotion) {
            if (cfg.speedManual) {
                if (!cfg.speedText.isEmpty()) {
                    speedKmh = cfg.manualSpeedKmh;
                }
            } else if (fix != null && fix.hasSpeed()) {
                speedKmh = NmeaParser.metersPerSecondToKmh(fix.speedMps);
            }
            if (cfg.courseManual) {
                if (!cfg.courseText.isEmpty()) {
                    courseDegrees = cfg.manualCourse;
                }
            } else if (fix != null && fix.hasBearing()) {
                courseDegrees = fix.bearing;
            }
        }
        boolean includeMotion = cfg.sendMotion
                && !Double.isNaN(speedKmh) && !Double.isNaN(courseDegrees);
        int speedKnots = includeMotion
                ? (int) Math.max(0, Math.min(999, Math.round(speedKmh / 1.852)))
                : 0;
        int course = includeMotion
                ? (int) (Math.round(courseDegrees) % 360)
                : 0;
        if (course < 0) {
            course += 360;
        }
        double transmittedAltitude = cfg.sendAltitude ? altitude : Double.NaN;

        String packet;
        try {
            packet = AprsPacket.packet(cfg.callsign, cfg.ssid, cfg.destination, cfg.path,
                    packetLat, packetLon, cfg.tableChar(), cfg.symbolChar(),
                    transmittedAltitude, cfg.comment, includeMotion, course, speedKnots);
        } catch (RuntimeException e) {
            String msg = "发送取消 " + time + "：报文构造失败（" + safe(e) + "）";
            Prefs.setLastStatus(p, msg);
            return new Result(false, false, timer, msg, "", cfg.positionDisplay(),
                    cfg.altText, lat, lon, distance, skipped, cfg.skipCount);
        }

        final AtomicBoolean networkOk = new AtomicBoolean(!cfg.useNetwork);
        final AtomicReference<String> networkError = new AtomicReference<>();
        Thread networkThread = null;
        if (cfg.useNetwork) {
            networkThread = new Thread(() -> {
                try {
                    AprsIsSession.get(context).send(packet, 20000L);
                    networkOk.set(true);
                } catch (AprsIsSession.AprsException e) {
                    networkError.set(e.getMessage());
                } catch (Throwable t) {
                    networkError.set(safe(t));
                }
            }, "aprs-net-send");
            networkThread.start();
        }
        // Start audio immediately; network connect/login runs in parallel.
        boolean audioOk = !cfg.useAudio;
        String audioError = null;
        if (cfg.useAudio) {
            try {
                AudioTx.play(context, packet, cfg.preCarrierMs);
                audioOk = true;
            } catch (Throwable t) {
                audioError = safe(t);
            }
        }
        if (networkThread != null) {
            try {
                networkThread.join(25000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (networkThread.isAlive()) {
                networkError.set("网络发送超时");
            }
        }
        boolean netOk = networkOk.get();
        String netErr = networkError.get();
        if (!netOk && !audioOk) {
            String msg = "发送失败 " + time + "："
                    + (netErr == null ? "" : "网络 " + netErr + "；")
                    + (audioError == null ? "" : "音频 " + audioError);
            Prefs.setLastStatus(p, msg);
            return new Result(false, false, timer, msg, packet, cfg.positionDisplay(),
                    cfg.altText, lat, lon, distance, skipped, cfg.skipCount);
        }

        String coordText;
        String altText;
        if (cfg.posManual) {
            coordText = cfg.positionDisplay();
        } else {
            String lonDms = AprsPacket.formatLonDms(lon);
            String latDms = AprsPacket.formatLatDms(lat);
            Prefs.put(p, Prefs.LON_TEXT, lonDms);
            Prefs.put(p, Prefs.LAT_TEXT, latDms);
            coordText = lonDms + "  " + latDms;
        }
        if (!cfg.sendAltitude) {
            altText = cfg.altText;
        } else if (cfg.altManual) {
            altText = cfg.altText;
        } else if (!Double.isNaN(altitude) && !Double.isInfinite(altitude)) {
            altText = formatAltitude(altitude);
            Prefs.put(p, Prefs.ALT, altText);
        } else {
            altText = "";
            Prefs.put(p, Prefs.ALT, "");
        }
        if (cfg.sendMotion && !cfg.speedManual) {
            String speedText = (fix != null && fix.hasSpeed())
                    ? formatSpeedKmh(fix.speedMps) : "";
            Prefs.put(p, Prefs.SPEED_TEXT, speedText);
        }
        if (cfg.sendMotion && !cfg.courseManual) {
            String courseText = (fix != null && fix.hasBearing())
                    ? formatCourse(fix.bearing) : "";
            Prefs.put(p, Prefs.COURSE_TEXT, courseText);
        }

        Prefs.setLastSent(p, lat, lon, System.currentTimeMillis());
        String motion = includeMotion
                ? String.format(Locale.US, "  ·  %d km/h  ·  %d°",
                Math.round(speedKmh), course)
                : "";
        String altInfo = (cfg.sendAltitude && !altText.isEmpty())
                ? "  ·  " + altText + " m"
                + (altitudeSource == null ? "" : "（" + altitudeSource + "）")
                : "";
        StringBuilder mode = new StringBuilder();
        if (cfg.useNetwork) {
            mode.append(netOk ? "网络成功" : "网络失败");
        }
        if (cfg.useAudio) {
            if (mode.length() > 0) {
                mode.append(" / ");
            }
            mode.append(audioOk ? "音频已发出" : "音频失败");
        }
        if (netErr != null) {
            mode.append("（").append(netErr).append("）");
        }
        if (audioError != null) {
            mode.append("（音频：").append(audioError).append("）");
        }
        String msg = "发送成功 " + time + "  ·  " + mode + "  ·  "
                + AprsPacket.formatPositionDms(lat, lon)
                + altInfo + motion + "\n" + packet;
        Prefs.setLastStatus(p, msg);
        return new Result(true, false, timer, msg, packet, coordText, altText,
                lat, lon, distance, 0, cfg.skipCount);
    }

    private static void broadcast(Context context, Result result) {
        try {
            Intent intent = new Intent(ACTION_RESULT);
            intent.setPackage(context.getPackageName());
            intent.putExtra(EXTRA_OK, result.ok);
            intent.putExtra(EXTRA_SKIPPED, result.skipped);
            intent.putExtra(EXTRA_TIMER, result.timer);
            intent.putExtra(EXTRA_MESSAGE, result.message);
            intent.putExtra(EXTRA_PACKET, result.packet);
            intent.putExtra(EXTRA_COORD, result.coordText);
            intent.putExtra(EXTRA_ALT, result.altText);
            context.sendBroadcast(intent);
        } catch (RuntimeException e) {
            Log.w(TAG, "broadcast failed", e);
        }
    }

    private static void post(Callback callback, Result result) {
        if (callback != null) {
            MAIN.post(() -> callback.onResult(result));
        }
    }

    private static void postTest(TestCallback callback, boolean ok, String message) {
        if (callback != null) {
            MAIN.post(() -> callback.onResult(ok, message));
        }
    }

    private static String timeNow() {
        return new SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new Date());
    }

    private static String safe(Throwable t) {
        String message = t == null ? null : t.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return t == null ? "未知错误" : t.getClass().getSimpleName();
        }
        return message;
    }
}
