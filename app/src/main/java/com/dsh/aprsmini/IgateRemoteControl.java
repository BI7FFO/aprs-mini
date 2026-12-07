package com.dsh.aprsmini;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Authenticated iGate pause/resume over APRS messages. */
final class IgateRemoteControl {

    static final String ACTION_STATE = "com.dsh.aprsmini.REMOTE_STATE";
    private static final long ACK_DELAY_MS = 500L;
    private static final long REPLY_DELAY_MS = 500L;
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
                && !Prefs.remoteResumeCode(p).trim().isEmpty();
    }

    /**
     * Detects the control channel, not a fixed code string.  Any directed
     * message from the configured remote callsign to this iGate callsign is
     * sensitive and must never be uploaded, even before it is known whether
     * the text is a pause or resume code.
     */
    static boolean isControlMessage(Context context, String tnc2) {
        if (context == null || tnc2 == null) {
            return false;
        }
        SharedPreferences p = Prefs.sp(context);
        if (!Prefs.igateEnabled(p)) {
            return false;
        }
        String target = Prefs.remoteTarget(p).trim();
        if (target.isEmpty() || !AprsPacket.isValidAddressee(target)) {
            return false;
        }
        Ax25Codec.Header h = Ax25Codec.parseTnc2(tnc2);
        if (h == null || h.source == null || h.info == null
                || h.info.length() < 11 || h.info.charAt(0) != ':'
                || h.info.charAt(10) != ':') {
            return false;
        }
        String own = AprsPacket.source(Prefs.callsign(p), Prefs.ssidText(p));
        String addressee = h.info.substring(1, 10).trim().toUpperCase(Locale.US);
        String from = AprsPacket.normalizeCallsign(h.source);
        return !own.isEmpty() && !from.isEmpty()
                && !from.equalsIgnoreCase(own)
                && own.equalsIgnoreCase(addressee)
                && targetMatches(target, from);
    }

    /** Returns true when this message is a valid control command. */
    static boolean handleReceived(Context context, String tnc2, String transport) {
        Control c = parse(context, tnc2);
        if (c == null || context == null) {
            return false;
        }
        if (!"音频".equals(transport)) {
            // Control codes are deliberately RF-only.  Accepting them over
            // APRS-IS would publish/execute a secret in a public network feed.
            return false;
        }

        // Every valid control message gets an ACK and the same on/off reply,
        // including retries and the case where the requested state is already
        // active.  Only the state change itself is conditional.
        EXECUTOR.schedule(() -> {
            if (!c.messageId.isEmpty()) {
                MessageSender.sendRemoteAck(context, c.from, c.messageId);
            }
            boolean changed = Prefs.igatePaused(Prefs.sp(context)) != c.pause;
            if (changed) {
                Prefs.putBool(Prefs.sp(context), Prefs.IGATE_PAUSED, c.pause);
                context.sendBroadcast(new Intent(ACTION_STATE)
                        .setPackage(context.getPackageName()));
            }
            EXECUTOR.schedule(() -> MessageSender.sendRemoteReply(
                    context, c.from, c.pause ? "off" : "on"),
                    REPLY_DELAY_MS, TimeUnit.MILLISECONDS);
        }, ACK_DELAY_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    /**
     * APRS-IS control is acknowledged but never executed.  The sender gets a
     * normal ACK on the same transport, while state, off/on reply and RF are
     * all left untouched.
     */
    static void ackNetworkOnly(Context context, String tnc2) {
        Control c = parse(context, tnc2);
        if (c == null || c.messageId.isEmpty()) {
            return;
        }
        EXECUTOR.schedule(() -> MessageSender.sendAck(
                        context, c.from, c.messageId, true, false),
                ACK_DELAY_MS, TimeUnit.MILLISECONDS);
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
                || !AprsPacket.isValidMessageText(resume)) {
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
