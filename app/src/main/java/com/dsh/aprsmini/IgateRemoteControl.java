package com.dsh.aprsmini;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Authenticated iGate pause/resume over APRS messages. */
final class IgateRemoteControl {

    static final String ACTION_STATE = "com.dsh.aprsmini.REMOTE_STATE";
    private static final long ACK_DELAY_MS = 500L;
    private static final long REPLY_DELAY_MS = 500L;
    private static final long DEDUPE_MS = 60000L;
    private static final Map<String, Long> SEEN = new LinkedHashMap<>();
    private static final ScheduledExecutorService EXECUTOR =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "aprs-igate-remote");
                t.setDaemon(true);
                return t;
            });

    private IgateRemoteControl() {
    }

    static boolean enabled(SharedPreferences p) {
        return Prefs.igateEnabled(p)
                && Prefs.remoteEnabled(p)
                && AprsPacket.isValidAddressee(Prefs.remoteTarget(p))
                && !Prefs.remoteTarget(p).trim().isEmpty()
                && !Prefs.remotePauseCode(p).trim().isEmpty()
                && !Prefs.remoteResumeCode(p).trim().isEmpty()
                && !Prefs.remotePauseCode(p).trim()
                .equalsIgnoreCase(Prefs.remoteResumeCode(p).trim());
    }

    static boolean isControlMessage(Context context, String tnc2) {
        return parse(context, tnc2) != null;
    }

    /** Returns true when this message is a valid control command. */
    static boolean handleReceived(Context context, String tnc2, String transport) {
        Control c = parse(context, tnc2);
        if (c == null || context == null) {
            return false;
        }
        boolean network = "网络".equals(transport);
        boolean audio = "音频".equals(transport);
        if (!network && !audio) {
            return false;
        }

        String dedupeKey = transport + "|" + c.from + "|"
                + (c.messageId.isEmpty() ? c.text : c.messageId);
        long now = System.currentTimeMillis();
        boolean duplicate;
        synchronized (SEEN) {
            SEEN.entrySet().removeIf(e -> now - e.getValue() > DEDUPE_MS);
            duplicate = SEEN.containsKey(dedupeKey);
            if (!duplicate) {
                SEEN.put(dedupeKey, now);
            }
        }

        if (duplicate) {
            // APRS retries still need an ACK, but must not toggle twice.
            if (!c.messageId.isEmpty()) {
                EXECUTOR.schedule(() -> MessageSender.sendAck(
                        context, c.from, c.messageId, network, audio),
                        ACK_DELAY_MS, TimeUnit.MILLISECONDS);
            }
            return true;
        }

        EXECUTOR.schedule(() -> {
            if (!c.messageId.isEmpty()) {
                MessageSender.sendAck(context, c.from, c.messageId, network, audio);
            }
            EXECUTOR.schedule(() -> {
                MessageSender.sendAutoReply(context, c.from, c.text, network, audio);
                Prefs.putBool(Prefs.sp(context), Prefs.IGATE_PAUSED, c.pause);
                context.sendBroadcast(new Intent(ACTION_STATE)
                        .setPackage(context.getPackageName()));
            }, REPLY_DELAY_MS, TimeUnit.MILLISECONDS);
        }, ACK_DELAY_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    static void toggleManually(Context context) {
        SharedPreferences p = Prefs.sp(context);
        Prefs.putBool(p, Prefs.IGATE_PAUSED, !Prefs.igatePaused(p));
        context.sendBroadcast(new Intent(ACTION_STATE)
                .setPackage(context.getPackageName()));
    }

    private static Control parse(Context context, String tnc2) {
        if (context == null || tnc2 == null) {
            return null;
        }
        SharedPreferences p = Prefs.sp(context);
        if (!enabled(p)) {
            return null;
        }
        Ax25Codec.Header h = Ax25Codec.parseTnc2(tnc2);
        if (h == null || h.source == null || h.info == null
                || h.info.length() < 11 || h.info.charAt(10) != ':') {
            return null;
        }
        String info = h.info;
        if (!info.startsWith(":") || info.startsWith("}")) {
            return null;
        }
        String own = AprsPacket.source(Prefs.callsign(p), Prefs.ssidText(p));
        String addressee = info.substring(1, 10).trim().toUpperCase(Locale.US);
        if (own.isEmpty() || !own.equalsIgnoreCase(addressee)) {
            return null;
        }
        String from = AprsPacket.normalizeCallsign(h.source);
        if (from.isEmpty() || from.equalsIgnoreCase(own)) {
            return null;
        }
        if (!targetMatches(Prefs.remoteTarget(p), from)) {
            return null;
        }

        String body = info.substring(11);
        String lower = body.toLowerCase(Locale.US);
        if (lower.startsWith("ack") || lower.startsWith("rej")) {
            return null;
        }
        String text = body;
        String messageId = "";
        int brace = body.lastIndexOf('{');
        if (brace >= 0) {
            text = body.substring(0, brace);
            String candidate = body.substring(brace + 1).trim();
            if (candidate.matches("[A-Za-z0-9]{1,5}")) {
                messageId = candidate;
            }
        }
        text = text.trim();
        if (text.isEmpty()) {
            return null;
        }

        String pause = Prefs.remotePauseCode(p).trim();
        String resume = Prefs.remoteResumeCode(p).trim();
        if (!AprsPacket.isValidMessageText(pause)
                || !AprsPacket.isValidMessageText(resume)
                || pause.equalsIgnoreCase(resume)) {
            return null;
        }
        boolean pauseAction;
        if (text.equals(pause)) {
            pauseAction = true;
        } else if (text.equals(resume)) {
            pauseAction = false;
        } else {
            return null;
        }
        return new Control(from, text, messageId, pauseAction);
    }

    private static boolean targetMatches(String rawTarget, String source) {
        String target = rawTarget == null ? "" : rawTarget.trim().toUpperCase(Locale.US);
        if (target.isEmpty()) {
            return false;
        }
        if (target.contains("-")) {
            return source.equalsIgnoreCase(target);
        }
        return source.equalsIgnoreCase(target)
                || source.toUpperCase(Locale.US).startsWith(target + "-");
    }

    private static final class Control {
        final String from;
        final String text;
        final String messageId;
        final boolean pause;

        Control(String from, String text, String messageId, boolean pause) {
            this.from = from;
            this.text = text;
            this.messageId = messageId;
            this.pause = pause;
        }
    }
}
