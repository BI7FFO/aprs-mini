package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Receive side of the shared APRS-IS session.
 *
 * <p>The socket itself belongs to {@link AprsIsSession}; this class only turns
 * inbound lines into records and answers the UI. Keeping it thin means the
 * station uses a single connection for both directions instead of one for
 * receiving and a fresh one per outgoing packet.
 */
public final class NetworkReceiver {

    public interface Listener {
        void onRecord(RecordEntry entry);

        void onStatus(String status);
    }

    private final Context context;
    private final Listener listener;
    private final AprsIsSession session;
    private volatile boolean running;

    public NetworkReceiver(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.session = AprsIsSession.get(this.context);
    }

    public boolean isRunning() {
        return running;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        session.setListener(new AprsIsSession.Listener() {
            @Override
            public void onLine(String tnc2) {
                if (running) {
                    handleLine(tnc2);
                }
            }

            @Override
            public void onState(boolean connected, String detail) {
                if (!running || listener == null) {
                    return;
                }
                boolean igateRfTx = Prefs.igateEnabled(Prefs.sp(context))
                        && Prefs.igateRfTx(Prefs.sp(context));
                listener.onStatus(connected
                        ? (igateRfTx ? "iGate 双向：APRS-IS 接收中" : "网络接收中")
                        : detail);
            }
        });
        session.start();
    }

    public void stop() {
        running = false;
        session.setListener(null);
        // The session keeps running for outgoing packets; its idle watchdog
        // releases the socket once nothing has used it for a while.
    }

    private void handleLine(String line) {
        if (IgateRemoteControl.isControlMessage(context, line)) {
            // Network control is acknowledged on APRS-IS but never executed,
            // never auto-replied, and never forwarded to RF.
            recordNetworkPacket(line);
            IgateRemoteControl.ackNetworkOnly(context, line);
            return;
        }
        IgateRfTransmitter.handleIsLine(context, line);
        recordNetworkPacket(line);
        AutoReplyHelper.handleReceived(context, line, "网络");
    }

    private void recordNetworkPacket(String line) {
        SharedPreferences p = Prefs.sp(context);
        String own = AprsPacket.source(Prefs.callsign(p), Prefs.ssidText(p));
        RecordEntry entry = AprsRecordParser.parse(line, "网络", own, true);
        if (entry == null) {
            return;
        }
        RecordStore.add(context, entry);
        if (listener != null) {
            listener.onRecord(entry);
        }
    }
}
