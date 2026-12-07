package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Handles directed messages addressed to this station: acknowledge on the
 * receiving transport, then optionally auto-reply on that same transport.
 */
final class AutoReplyHelper {

    private static final long ACK_DELAY_MS = 500L;
    private static final long MIN_REPLY_DELAY_MS = 500L;
    private static final Set<String> SEEN = new LinkedHashSet<>();

    private static final ScheduledExecutorService EXECUTOR =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "aprs-auto-reply");
                t.setDaemon(true);
                return t;
            });

    private AutoReplyHelper() {
    }

    static void handleReceived(Context context, String tnc2, String transport) {
        if (context == null) {
            return;
        }
        Ax25Codec.Header header = Ax25Codec.parseTnc2(tnc2);
        if (header == null || header.info == null
                || header.source == null || header.info.length() < 11) {
            return;
        }
        String info = header.info;
        if (!info.startsWith(":") || info.charAt(10) != ':') {
            return;
        }
        if (IgateRemoteControl.isControlMessage(context, tnc2)) {
            return;
        }
        SharedPreferences p = Prefs.sp(context);
        String own = AprsPacket.source(Prefs.callsign(p), Prefs.ssidText(p));
        String from = AprsPacket.normalizeCallsign(header.source);
        String addressee = info.substring(1, 10).trim().toUpperCase(Locale.US);
        if (own.isEmpty() || from.isEmpty()
                || from.equals(AprsPacket.normalizeCallsign(own))
                || !own.equals(addressee)) {
            return;
        }

        String body = info.substring(11);
        String lower = body.toLowerCase(Locale.US);
        if (lower.startsWith("ack") || lower.startsWith("rej")) {
            // Our own outgoing message was acknowledged (or rejected).
            MessageRetryTracker.onInbound(context, from, body);
            return;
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
        if (text.trim().isEmpty()) {
            return;
        }

        boolean network = "网络".equals(transport);
        boolean audio = "音频".equals(transport);
        if (!network && !audio) {
            return;
        }

        if (!messageId.isEmpty()) {
            String key = transport + "|" + from + "|" + messageId;
            synchronized (SEEN) {
                if (SEEN.contains(key)) {
                    return;
                }
                SEEN.add(key);
                while (SEEN.size() > 100) {
                    String first = SEEN.iterator().next();
                    SEEN.remove(first);
                }
            }
        }

        MessageNotifier.notifyReceived(context, from, text.trim());

        final String ackId = messageId;
        boolean ackWanted = Prefs.sendAckEnabled(p) && !ackId.isEmpty();
        String replyRaw = Prefs.autoReplyText(p);
        boolean replyWanted = Prefs.autoReplyEnabled(p)
                && AprsPacket.isValidMessageText(replyRaw);
        String reply = replyRaw.trim();
        int seconds = Prefs.autoReplyDelaySeconds(p);
        long replyDelayMs = Math.max(MIN_REPLY_DELAY_MS, seconds * 1000L);

        if (ackWanted) {
            EXECUTOR.schedule(() -> {
                MessageSender.sendAck(context, from, ackId, network, audio);
                if (replyWanted) {
                    EXECUTOR.schedule(() -> MessageSender.sendAutoReply(
                            context, from, reply, network, audio), replyDelayMs,
                            TimeUnit.MILLISECONDS);
                }
            }, ACK_DELAY_MS, TimeUnit.MILLISECONDS);
        } else if (replyWanted) {
            EXECUTOR.schedule(() -> MessageSender.sendAutoReply(
                    context, from, reply, network, audio), replyDelayMs,
                    TimeUnit.MILLISECONDS);
        }
    }
}
