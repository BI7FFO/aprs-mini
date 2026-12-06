package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Receive-only RF-to-APRS-IS iGate. It never opens a downlink and only accepts
 * packets heard through the audio receiver.
 */
final class IgateUploader {

    private static final long DUPLICATE_WINDOW_MS = 60000L;
    private static final int MAX_TRACKED = 256;

    private static final Map<String, Long> SEEN = new LinkedHashMap<>();
    private static final Map<String, Long> LAST_BY_SOURCE = new LinkedHashMap<>();
    private static final Object LOCK = new Object();
    private static final ExecutorService EXECUTOR =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "aprs-igate-upload");
                t.setDaemon(true);
                return t;
            });

    private IgateUploader() {
    }

    static boolean eligible(SharedPreferences p) {
        return Prefs.igateEnabled(p)
                && Prefs.useNetwork(p)
                && !Prefs.useAudio(p)
                && "10".equals(AprsPacket.normalizeSsid(Prefs.ssidText(p)))
                && "/r".equals(Prefs.icon(p))
                && !Prefs.fuzzy(p)
                && !Prefs.callsign(p).trim().isEmpty();
    }

    static void handleReceived(Context context, String tnc2) {
        if (context == null) {
            return;
        }
        SharedPreferences p = Prefs.sp(context);
        if (!eligible(p) || !LocationHelper.hasFine(context)) {
            return;
        }
        Ax25Codec.Header header = Ax25Codec.parseTnc2(tnc2);
        if (header == null || header.info == null
                || header.source == null || header.source.isEmpty()
                || header.destination == null || header.destination.isEmpty()) {
            return;
        }
        String info = header.info;
        if (info.isEmpty() || info.startsWith("?") || info.startsWith("}")) {
            return;
        }
        String path = header.path == null ? "" : header.path.trim();
        String upperPath = path.toUpperCase(Locale.US);
        if (upperPath.contains("TCPIP") || upperPath.contains("TCPXX")
                || upperPath.contains("NOGATE") || upperPath.contains("RFONLY")) {
            return;
        }
        if (hasQConstruct(path)) {
            return;
        }

        String source = AprsPacket.normalizeCallsign(header.source);
        String igateCall = AprsPacket.source(
                Prefs.callsign(p), "10");
        if (source.equalsIgnoreCase(igateCall)) {
            return;
        }

        long now = System.currentTimeMillis();
        int cooldownSeconds = Prefs.igateCooldownSeconds(p);
        String dedupKey = source + ">" + header.destination + ":" + info;
        synchronized (LOCK) {
            prune(now);
            Long duplicateAt = SEEN.get(dedupKey);
            if (duplicateAt != null && now - duplicateAt < DUPLICATE_WINDOW_MS) {
                return;
            }
            if (cooldownSeconds > 0) {
                Long last = LAST_BY_SOURCE.get(source);
                if (last != null && now - last < cooldownSeconds * 1000L) {
                    return;
                }
            }
            SEEN.put(dedupKey, now);
            LAST_BY_SOURCE.put(source, now);
            while (SEEN.size() > MAX_TRACKED) {
                SEEN.remove(SEEN.keySet().iterator().next());
            }
            while (LAST_BY_SOURCE.size() > MAX_TRACKED) {
                LAST_BY_SOURCE.remove(LAST_BY_SOURCE.keySet().iterator().next());
            }
        }

        StringBuilder upload = new StringBuilder();
        upload.append(source).append('>').append(header.destination);
        if (!path.isEmpty()) {
            upload.append(',').append(path);
        }
        upload.append(",qAO,").append(igateCall).append(':').append(info);
        String packet = upload.toString();
        String server = Prefs.server(p).trim();
        int port;
        try {
            port = Integer.parseInt(Prefs.port(p).trim());
        } catch (NumberFormatException e) {
            return;
        }
        int passcode = AprsPacket.passcode(Prefs.callsign(p));
        EXECUTOR.execute(() -> {
            // iGate may have been switched off while this upload was queued.
            if (!eligible(Prefs.sp(context))) {
                return;
            }
            try {
                AprsClient.sendBeacon(server, port, igateCall, passcode, packet);
            } catch (Throwable ignored) {
            }
        });
    }

    private static boolean hasQConstruct(String path) {
        if (path.isEmpty()) {
            return false;
        }
        for (String segment : path.split(",")) {
            String s = segment.trim();
            if (s.matches("(?i)q[A-Za-z]{2,3}")) {
                return true;
            }
        }
        return false;
    }

    private static void prune(long now) {
        SEEN.entrySet().removeIf(e -> now - e.getValue() > DUPLICATE_WINDOW_MS);
        LAST_BY_SOURCE.entrySet().removeIf(e -> now - e.getValue() > 300000L);
    }
}
