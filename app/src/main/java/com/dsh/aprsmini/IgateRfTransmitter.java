package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * APRS-IS to RF message gate.
 *
 * <p>Only messages addressed to a station recently heard on RF are emitted,
 * and only when the sender has not been heard directly on RF and the addressee
 * has not recently appeared on APRS-IS.  RF output uses the mandatory
 * third-party encapsulation and is never a raw APRS-IS packet.
 */
final class IgateRfTransmitter {

    private static final long RF_LOCAL_WINDOW_MS = 60L * 60L * 1000L;
    private static final long RF_SENDER_WINDOW_MS = 10L * 60L * 1000L;
    private static final long INTERNET_WINDOW_MS = 60L * 60L * 1000L;
    private static final long DEDUPE_WINDOW_MS = 60L * 1000L;
    private static final long DEST_SPACING_MS = 5L * 1000L;
    private static final int MAX_TRACKED = 512;

    private static final Map<String, Long> RF_HEARD = new LinkedHashMap<>();
    private static final Map<String, Long> INTERNET_HEARD = new LinkedHashMap<>();
    private static final Map<String, Long> LAST_SENT = new LinkedHashMap<>();
    private static final Map<String, Long> SEEN = new LinkedHashMap<>();
    private static final Object LOCK = new Object();
    private static final ExecutorService EXECUTOR =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "aprs-igate-rf-tx");
                t.setDaemon(true);
                return t;
            });

    private IgateRfTransmitter() {
    }

    /** Records an RF-heard station for both gate directions. */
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
        synchronized (LOCK) {
            prune(now);
            RF_HEARD.put(key(h.source), now);
        }
    }

    /** Examines one APRS-IS line and emits an RF message when all rules pass. */
    static void handleIsLine(Context context, String line) {
        if (context == null || line == null) {
            return;
        }
        SharedPreferences p = Prefs.sp(context);
        if (!Prefs.igateEnabled(p) || !Prefs.igateRfTx(p)
                || !Prefs.useNetwork(p) || !Prefs.useAudio(p)
                || Prefs.callsign(p).trim().isEmpty()
                || !LocationHelper.hasFine(context)) {
            return;
        }
        Ax25Codec.Header h = Ax25Codec.parseTnc2(line);
        if (h == null || h.source == null || h.destination == null
                || h.info == null || h.info.length() < 11) {
            return;
        }
        String info = h.info;
        if (!info.startsWith(":") || info.startsWith("}")) {
            return;
        }
        String addressee = info.substring(1, 10).trim();
        if (addressee.isEmpty()) {
            return;
        }
        String source = key(h.source);
        String dest = key(addressee);
        String path = h.path == null ? "" : h.path.trim().toUpperCase(Locale.US);
        if (path.contains("TCPXX") || path.contains("NOGATE")
                || path.contains("RFONLY")) {
            return;
        }

        long now = System.currentTimeMillis();
        boolean internetSource = path.contains("TCPIP") || path.contains("TCPXX");
        synchronized (LOCK) {
            prune(now);
            if (internetSource) {
                INTERNET_HEARD.put(source, now);
            }
            Long destRf = RF_HEARD.get(dest);
            if (destRf == null || now - destRf > RF_LOCAL_WINDOW_MS) {
                return;
            }
            Long senderRf = RF_HEARD.get(source);
            if (senderRf != null && now - senderRf <= RF_SENDER_WINDOW_MS) {
                return;
            }
            Long destInternet = INTERNET_HEARD.get(dest);
            if (destInternet != null && now - destInternet <= INTERNET_WINDOW_MS) {
                return;
            }
            String dedupeKey = source + ">" + dest + ":" + info;
            Long previous = SEEN.get(dedupeKey);
            if (previous != null && now - previous <= DEDUPE_WINDOW_MS) {
                return;
            }
            Long lastSent = LAST_SENT.get(dest);
            if (lastSent != null && now - lastSent < DEST_SPACING_MS) {
                return;
            }
            SEEN.put(dedupeKey, now);
            LAST_SENT.put(dest, now);
        }

        String igateCall = AprsPacket.source(Prefs.callsign(p), "10");
        if (source.equalsIgnoreCase(igateCall)) {
            return;
        }
        String rfPacket = igateCall + ">APRS:}"
                + h.source + ">" + h.destination
                + ",TCPIP," + igateCall + "*:" + info;
        int preCarrier = 300;
        try {
            preCarrier = Integer.parseInt(Prefs.preCarrier(p).trim());
        } catch (NumberFormatException ignored) {
        }
        final int carrier = Math.max(0, Math.min(900, preCarrier));
        EXECUTOR.execute(() -> {
            SharedPreferences current = Prefs.sp(context);
            if (!Prefs.igateEnabled(current) || !Prefs.igateRfTx(current)) {
                return;
            }
            try {
                AudioTx.play(context, rfPacket, carrier);
            } catch (Exception e) {
                Log.e("APRS-IgateRfTx", "RF transmit failed", e);
            }
        });
    }

    private static String key(String call) {
        String normalized = AprsPacket.normalizeCallsign(call);
        return normalized.isEmpty()
                ? call.trim().toUpperCase(Locale.US) : normalized.toUpperCase(Locale.US);
    }

    private static void prune(long now) {
        RF_HEARD.entrySet().removeIf(e -> now - e.getValue() > RF_LOCAL_WINDOW_MS);
        INTERNET_HEARD.entrySet().removeIf(e -> now - e.getValue() > INTERNET_WINDOW_MS);
        SEEN.entrySet().removeIf(e -> now - e.getValue() > DEDUPE_WINDOW_MS);
        LAST_SENT.entrySet().removeIf(e -> now - e.getValue() > DEST_SPACING_MS * 2);
        trim(RF_HEARD);
        trim(INTERNET_HEARD);
        trim(SEEN);
        trim(LAST_SENT);
    }

    private static void trim(Map<String, Long> map) {
        while (map.size() > MAX_TRACKED) {
            map.remove(map.keySet().iterator().next());
        }
    }
}
