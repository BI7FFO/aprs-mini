package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * RF-to-APRS-IS upload path. RF output, when enabled, is handled by
 * {@link IgateRfTransmitter} through the same iGate state machine.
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
                && !Prefs.igatePaused(p)
                && Prefs.useNetwork(p)
                && "10".equals(AprsPacket.normalizeSsid(Prefs.ssidText(p)))
                && "/r".equals(Prefs.icon(p))
                && !Prefs.fuzzy(p)
                && !Prefs.callsign(p).trim().isEmpty();
    }

    static void handleReceived(Context context, String tnc2) {
        if (context == null) {
            return;
        }
        if (IgateRemoteControl.isControlMessage(context, tnc2)) {
            // The remote-control secret must never be uploaded to APRS-IS.
            return;
        }
        IgateRfTransmitter.noteRfPacket(context, tnc2);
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
        // A third-party RF packet is unboxed: the RF header and the leading
        // } are removed, and the inner APRS packet is what goes to APRS-IS.
        if (info.startsWith("}")) {
            Ax25Codec.Header inner = Ax25Codec.parseTnc2(info.substring(1));
            if (inner == null || inner.info == null
                    || inner.source == null || inner.source.isEmpty()
                    || inner.destination == null || inner.destination.isEmpty()) {
                return;
            }
            header = inner;
            info = inner.info;
        }
        if (info.isEmpty() || info.startsWith("?")) {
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
        upload.append(',').append(Prefs.igateRfTx(p) ? "qAR" : "qAO")
                .append(',').append(igateCall).append(':').append(info);
        final String packet = upload.toString();
        EXECUTOR.execute(() -> {
            // iGate may have been switched off while this upload was queued.
            if (!eligible(Prefs.sp(context))) {
                return;
            }
            // Never blocks the audio thread: a dropped packet just stays local.
            AprsIsSession.get(context).trySend(packet);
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
