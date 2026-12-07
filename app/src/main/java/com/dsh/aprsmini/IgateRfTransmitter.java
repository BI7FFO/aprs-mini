package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * APRS-IS to RF message gate, following the conservative APRS-IS rules.
 */
final class IgateRfTransmitter {

    private static final long RF_LOCAL_WINDOW_MS = 60L * 60L * 1000L;
    private static final long RF_SENDER_WINDOW_MS = 10L * 60L * 1000L;
    private static final long INTERNET_WINDOW_MS = 60L * 60L * 1000L;
    private static final long DEDUPE_WINDOW_MS = 60L * 1000L;
    private static final long DEST_SPACING_MS = 5L * 1000L;
    private static final int MAX_TRACKED = 512;

    private static final Map<String, Heard> RF_HEARD = new LinkedHashMap<>();
    private static final Map<String, Long> INTERNET_HEARD = new LinkedHashMap<>();
    private static final Map<String, Position> RF_POSITION = new LinkedHashMap<>();
    private static final Map<String, Long> LAST_SENT = new LinkedHashMap<>();
    private static final Map<String, Long> SEEN = new LinkedHashMap<>();
    private static final Object LOCK = new Object();
    private static long lastGlobalTx;
    private static final ExecutorService EXECUTOR =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "aprs-igate-rf-tx");
                t.setDaemon(true);
                return t;
            });

    private IgateRfTransmitter() {
    }

    /** Records an RF-heard station, its hop count and its latest position. */
    static void noteRfPacket(Context context, String tnc2) {
        if (context == null) {
            return;
        }
        SharedPreferences p = Prefs.sp(context);
        if (!Prefs.igateEnabled(p) || !Prefs.igateRfTx(p)
                || !LocationHelper.hasFine(context)) {
            return;
        }
        Ax25Codec.Header h = Ax25Codec.parseTnc2(tnc2);
        if (h == null || h.source == null || h.source.trim().isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        String source = key(h.source);
        String info = h.info == null ? "" : h.info;
        int hops = hops(h.path);
        synchronized (LOCK) {
            prune(now);
            RF_HEARD.put(source, new Heard(now, hops));
            if (isPosition(info)) {
                RF_POSITION.put(source, new Position(source, h.destination, info, now));
            }
            if (info.startsWith("}")) {
                Ax25Codec.Header inner = Ax25Codec.parseTnc2(info.substring(1));
                if (inner != null && inner.info != null) {
                    String innerPath = inner.path == null ? "" : inner.path;
                    if (internetPath(innerPath)) {
                        INTERNET_HEARD.put(key(inner.source), now);
                    }
                    if (isMessage(inner.info)) {
                        SEEN.put(messageKey(inner.source, addressee(inner.info),
                                inner.info), now);
                    }
                }
            }
        }
    }

    /** Examines one APRS-IS line and emits RF only when every rule passes. */
    static void handleIsLine(Context context, String line) {
        if (context == null || line == null) {
            return;
        }
        if (IgateRemoteControl.isControlMessage(context, line)) {
            return;
        }
        SharedPreferences p = Prefs.sp(context);
        if (!Prefs.igateEnabled(p) || Prefs.igatePaused(p) || !Prefs.igateRfTx(p)
                || !Prefs.useNetwork(p) || !Prefs.useAudio(p)
                || Prefs.callsign(p).trim().isEmpty()
                || !LocationHelper.hasFine(context)) {
            return;
        }
        Ax25Codec.Header h = Ax25Codec.parseTnc2(line);
        if (h == null || h.source == null || h.destination == null
                || h.info == null || !isMessage(h.info)) {
            return;
        }
        String info = h.info;
        if (info.startsWith("}")) {
            return;
        }
        String addressee = addressee(info);
        if (addressee.isEmpty()) {
            return;
        }
        String source = key(h.source);
        String dest = key(addressee);
        String path = h.path == null ? "" : h.path;
        if (bannedPath(path)) {
            return;
        }
        if (!IgateLists.allow(context, source)) {
            return;
        }

        long now = System.currentTimeMillis();
        int maxHops = maxHops(p);
        long globalSeconds = globalSeconds(p);
        synchronized (LOCK) {
            prune(now);
            if (internetPath(path)) {
                INTERNET_HEARD.put(source, now);
            }
            Heard destRf = RF_HEARD.get(dest);
            if (destRf == null || now - destRf.at > RF_LOCAL_WINDOW_MS
                    || (maxHops >= 0 && destRf.hops > maxHops)) {
                return;
            }
            Heard senderRf = RF_HEARD.get(source);
            if (senderRf != null && now - senderRf.at <= RF_SENDER_WINDOW_MS) {
                return;
            }
            Long destInternet = INTERNET_HEARD.get(dest);
            if (destInternet != null && now - destInternet <= INTERNET_WINDOW_MS) {
                return;
            }
            String key = messageKey(h.source, addressee, info);
            Long previous = SEEN.get(key);
            if (previous != null && now - previous <= DEDUPE_WINDOW_MS) {
                return;
            }
            Long lastSent = LAST_SENT.get(dest);
            if (lastSent != null && now - lastSent < DEST_SPACING_MS) {
                return;
            }
            if (globalSeconds > 0 && now - lastGlobalTx < globalSeconds * 1000L) {
                return;
            }
            SEEN.put(key, now);
            LAST_SENT.put(dest, now);
            lastGlobalTx = now;
        }

        String igateCall = AprsPacket.source(Prefs.callsign(p), "10");
        if (source.equalsIgnoreCase(igateCall)) {
            return;
        }
        boolean gatePath = Prefs.igateGatePath(p);
        List<String> packets = new ArrayList<>();
        synchronized (LOCK) {
            Position position = RF_POSITION.get(source);
            if (position != null && now - position.at <= RF_LOCAL_WINDOW_MS) {
                packets.add(thirdParty(igateCall, position.source,
                        position.destination, position.info, gatePath));
            }
        }
        packets.add(thirdParty(igateCall, h.source, h.destination, info, gatePath));
        final int preCarrier = preCarrier(p);
        EXECUTOR.execute(() -> {
            SharedPreferences current = Prefs.sp(context);
            if (!Prefs.igateEnabled(current) || !Prefs.igateRfTx(current)) {
                return;
            }
            for (String packet : packets) {
                try {
                    AudioTx.play(context, packet, preCarrier);
                } catch (Exception e) {
                    Log.e("APRS-IgateRfTx", "RF transmit failed", e);
                    return;
                }
            }
        });
    }

    private static String thirdParty(String igateCall, String source,
                                     String destination, String info,
                                     boolean gatePath) {
        return igateCall + ">APRS" + (gatePath ? ",WIDE1-1" : "")
                + ":}" + source + ">" + destination
                + ",TCPIP," + igateCall + "*:" + info;
    }

    private static boolean isMessage(String info) {
        return info != null && info.length() >= 11 && info.charAt(0) == ':';
    }

    private static String addressee(String info) {
        if (!isMessage(info)) {
            return "";
        }
        return info.substring(1, 10).trim();
    }

    private static boolean isPosition(String info) {
        return info != null && !info.isEmpty()
                && (info.charAt(0) == '!' || info.charAt(0) == '='
                || info.charAt(0) == '/' || info.charAt(0) == '@');
    }

    private static boolean internetPath(String path) {
        String upper = path == null ? "" : path.toUpperCase(Locale.US);
        return upper.contains("TCPIP") || upper.contains("TCPXX");
    }

    private static boolean bannedPath(String path) {
        String upper = path == null ? "" : path.toUpperCase(Locale.US);
        return upper.contains("TCPXX") || upper.contains("NOGATE")
                || upper.contains("RFONLY");
    }

    private static int hops(String path) {
        if (path == null || path.trim().isEmpty()) {
            return 0;
        }
        int count = 0;
        for (String part : path.split(",")) {
            if (!part.trim().isEmpty()) {
                count++;
            }
        }
        return count;
    }

    private static int maxHops(SharedPreferences p) {
        String raw = Prefs.igateMaxHops(p).trim();
        if (raw.isEmpty()) {
            return -1;
        }
        try {
            return Math.max(0, Math.min(99, Integer.parseInt(raw)));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static long globalSeconds(SharedPreferences p) {
        String raw = Prefs.igateGlobalInterval(p).trim();
        if (raw.isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Math.min(86400, Long.parseLong(raw)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int preCarrier(SharedPreferences p) {
        try {
            return Math.max(0, Math.min(900,
                    Integer.parseInt(Prefs.preCarrier(p).trim())));
        } catch (NumberFormatException e) {
            return 300;
        }
    }

    private static String messageKey(String source, String addressee, String info) {
        return key(source) + ">" + key(addressee) + ":" + info;
    }

    private static String key(String call) {
        String normalized = AprsPacket.normalizeCallsign(call);
        return (normalized.isEmpty() ? call.trim() : normalized)
                .toUpperCase(Locale.US);
    }

    private static void prune(long now) {
        RF_HEARD.entrySet().removeIf(e -> now - e.getValue().at > RF_LOCAL_WINDOW_MS);
        INTERNET_HEARD.entrySet().removeIf(e -> now - e.getValue() > INTERNET_WINDOW_MS);
        RF_POSITION.entrySet().removeIf(e -> now - e.getValue().at > RF_LOCAL_WINDOW_MS);
        SEEN.entrySet().removeIf(e -> now - e.getValue() > DEDUPE_WINDOW_MS);
        LAST_SENT.entrySet().removeIf(e -> now - e.getValue() > DEST_SPACING_MS * 2);
        trim(RF_HEARD);
        trim(INTERNET_HEARD);
        trim(RF_POSITION);
        trim(SEEN);
        trim(LAST_SENT);
    }

    private static void trim(Map<String, ?> map) {
        while (map.size() > MAX_TRACKED) {
            map.remove(map.keySet().iterator().next());
        }
    }

    private static final class Heard {
        final long at;
        final int hops;

        Heard(long at, int hops) {
            this.at = at;
            this.hops = hops;
        }
    }

    private static final class Position {
        final String source;
        final String destination;
        final String info;
        final long at;

        Position(String source, String destination, String info, long at) {
            this.source = source;
            this.destination = destination;
            this.info = info;
            this.at = at;
        }
    }
}
