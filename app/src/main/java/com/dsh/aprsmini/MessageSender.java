package com.dsh.aprsmini;

import android.content.Context;

/** Builds and sends an APRS message over network and/or AFSK audio. */
public final class MessageSender {

    public static final class Result {
        public final boolean ok;
        public final String message;

        Result(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }
    }

    private MessageSender() {
    }

    public static Result send(Context context, String addressee, String text,
                              boolean useNetwork, boolean useAudio, String messageId) {
        String to = AprsPacket.normalizeCallsign(addressee);
        String body = text == null ? "" : text.trim();
        if (!AprsPacket.isValidAddressee(to)) {
            return new Result(false, "收信人格式不正确，最多 9 个字母/数字，可带 -SSID");
        }
        if (body.isEmpty()) {
            return new Result(false, "消息不能为空");
        }
        if (!AprsPacket.isValidMessageText(body)) {
            return new Result(false, "消息只允许可打印 ASCII（不含 | ~ {），最多 67 个字符");
        }
        if (!useNetwork && !useAudio) {
            return new Result(false, "请至少选择一种发送方式");
        }

        BeaconSender.Config cfg = BeaconSender.Config.load(context);
        String validation = cfg.validateForMessage();
        if (validation != null) {
            return new Result(false, validation);
        }
        if (useNetwork && !cfg.useNetwork) {
            return new Result(false, "设置中未启用网络，不能通过网络发送");
        }
        if (useAudio && !AprsPacket.isAudioCompatibleSsid(cfg.ssid)) {
            return new Result(false, "当前 SSID 不支持音频方式");
        }

        String id = messageId == null || messageId.isEmpty()
                ? String.format(java.util.Locale.US, "%05d",
                System.currentTimeMillis() % 100000)
                : messageId;
        String packet = AprsPacket.messagePacket(cfg.source, cfg.destination,
                cfg.path, to, body, id);

        boolean netOk = !useNetwork;
        String netError = null;
        if (useNetwork) {
            try {
                AprsIsSession.get(context).send(packet, 20000L);
                netOk = true;
            } catch (Throwable t) {
                netError = safe(t);
            }
        }

        boolean audioOk = !useAudio;
        String audioError = null;
        if (useAudio) {
            try {
                AudioTx.play(context, packet, cfg.preCarrierMs);
                audioOk = true;
            } catch (Throwable t) {
                audioError = safe(t);
            }
        }

        if (!netOk && !audioOk) {
            return new Result(false, "发送失败：网络 " + (netError == null ? "—" : netError)
                    + "；音频 " + (audioError == null ? "—" : audioError));
        }

        StringBuilder mode = new StringBuilder();
        if (useNetwork) {
            mode.append(netOk ? "网络已发出" : "网络失败");
        }
        if (useAudio) {
            if (mode.length() > 0) {
                mode.append(" / ");
            }
            mode.append(audioOk ? "音频已发出" : "音频失败");
        }
        return new Result(true, "已发送 · " + mode + " · " + to + " · " + body);
    }

    /** Sends an APRS acknowledgement (ack + received message number). */
    public static Result sendAck(Context context, String addressee, String messageId,
                                 boolean useNetwork, boolean useAudio) {
        String id = messageId == null ? "" : messageId.trim();
        if (!id.matches("[A-Za-z0-9]{1,5}")) {
            return new Result(false, "回执编号无效");
        }
        return sendBare(context, addressee, "ack" + id, useNetwork, useAudio);
    }

    /** Sends an automatically generated reply without adding a message number. */
    public static Result sendAutoReply(Context context, String addressee, String text,
                                       boolean useNetwork, boolean useAudio) {
        return sendBare(context, addressee, text, useNetwork, useAudio);
    }

    /** Remote-control ACK: RF/AFSK only, never APRS-IS. */
    public static Result sendRemoteAck(Context context, String addressee, String messageId) {
        return sendAck(context, addressee, messageId, false, true);
    }

    /** Remote-control reply: RF/AFSK only, never APRS-IS. */
    public static Result sendRemoteReply(Context context, String addressee, String text) {
        return sendBare(context, addressee, text, false, true);
    }

    private static Result sendBare(Context context, String addressee, String text,
                                   boolean useNetwork, boolean useAudio) {
        String to = AprsPacket.normalizeCallsign(addressee);
        String body = text == null ? "" : text.trim();
        if (!AprsPacket.isValidAddressee(to)) {
            return new Result(false, "收信人格式不正确");
        }
        if (body.isEmpty() || !AprsPacket.isValidMessageText(body)) {
            return new Result(false, "消息只允许可打印 ASCII（不含 | ~ {），最多 67 个字符");
        }
        if (!useNetwork && !useAudio) {
            return new Result(false, "没有可用的回信方式");
        }

        BeaconSender.Config cfg = BeaconSender.Config.load(context);
        String validation = cfg.validateForMessage();
        if (validation != null) {
            return new Result(false, validation);
        }
        if (useAudio && !AprsPacket.isAudioCompatibleSsid(cfg.ssid)) {
            return new Result(false, "当前 SSID 不支持音频方式");
        }
        String packet = AprsPacket.messagePacket(cfg.source, cfg.destination,
                cfg.path, to, body, "");

        boolean netOk = !useNetwork;
        String netError = null;
        if (useNetwork) {
            try {
                AprsIsSession.get(context).send(packet, 20000L);
                netOk = true;
            } catch (Throwable t) {
                netError = safe(t);
            }
        }

        boolean audioOk = !useAudio;
        String audioError = null;
        if (useAudio) {
            try {
                AudioTx.play(context, packet, cfg.preCarrierMs);
                audioOk = true;
            } catch (Throwable t) {
                audioError = safe(t);
            }
        }

        if (!netOk && !audioOk) {
            return new Result(false, "发送失败：网络 " + (netError == null ? "—" : netError)
                    + "；音频 " + (audioError == null ? "—" : audioError));
        }
        return new Result(true, "已发送回信");
    }

    private static String safe(Throwable t) {
        String msg = t.getMessage();
        return msg == null || msg.trim().isEmpty() ? t.getClass().getSimpleName() : msg;
    }
}
