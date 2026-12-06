package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Persistent APRS-IS receive stream. It is not a polling loop: the server
 * pushes filtered messages over the open TCP connection. Reconnects only after
 * a network/socket failure.
 */
public final class NetworkReceiver {

    public interface Listener {
        void onRecord(RecordEntry entry);

        void onStatus(String status);
    }

    private final Context context;
    private final Listener listener;
    private volatile boolean running;
    private Thread thread;
    private Socket socket;

    public NetworkReceiver(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    public boolean isRunning() {
        return running;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        thread = new Thread(this::loop, "aprs-net-rx");
        thread.start();
    }

    public void stop() {
        running = false;
        closeSocket();
        Thread t = thread;
        thread = null;
        if (t != null) {
            t.interrupt();
        }
    }

    private void loop() {
        while (running) {
            SharedPreferences p = Prefs.sp(context);
            String call = Prefs.callsign(p).trim();
            String server = Prefs.server(p).trim();
            int port;
            try {
                port = Integer.parseInt(Prefs.port(p).trim());
            } catch (NumberFormatException e) {
                port = 14580;
            }
            if (call.isEmpty() || server.isEmpty()) {
                status("网络接收等待呼号/服务器");
                sleep(5000);
                continue;
            }
            int ownSsid = Prefs.ssid(p);
            String own = ownSsid == 0 ? call : AprsPacket.source(call, ownSsid);
            // Login as the station's own CALL-SSID. APRS-IS delivers directed
            // messages addressed to the login callsign by default; using a
            // different -14/-15 login caused messages to CALL-SSID to be missed
            // on servers where the g/ filter is not honored.
            String loginCall = own;
            int passcode = AprsPacket.passcode(call);
            try {
                status("网络接收连接中…");
                Socket s = new Socket();
                socket = s;
                s.setTcpNoDelay(true);
                s.connect(new InetSocketAddress(server, port), 10000);
                s.setSoTimeout(60000);
                BufferedReader in = new BufferedReader(new InputStreamReader(
                        s.getInputStream(), StandardCharsets.UTF_8));
                BufferedWriter out = new BufferedWriter(new OutputStreamWriter(
                        s.getOutputStream(), StandardCharsets.UTF_8));
                out.write("user " + loginCall + " pass " + passcode
                        + " vers APRSMini 1.0\r\n");
                out.flush();
                boolean verified = false;
                long deadline = System.currentTimeMillis() + 12000;
                while (running && System.currentTimeMillis() < deadline) {
                    String line = in.readLine();
                    if (line == null) {
                        throw new IllegalStateException("服务器断开");
                    }
                    String lower = line.toLowerCase(Locale.US);
                    if (lower.contains("logresp")) {
                        if (lower.contains("verified")) {
                            verified = true;
                            break;
                        }
                        throw new IllegalStateException("登录未通过");
                    }
                }
                if (!verified) {
                    throw new IllegalStateException("登录超时");
                }
                StringBuilder filter = new StringBuilder("filter g/").append(call);
                if (Prefs.acceptOtherSsid(p)) {
                    for (int ssid = 0; ssid <= 15; ssid++) {
                        if (call.length() + 1 + String.valueOf(ssid).length() > 9) {
                            continue;
                        }
                        filter.append(" g/").append(call).append('-').append(ssid);
                    }
                } else {
                    filter.append(" g/").append(own);
                }
                out.write(filter.toString() + "\r\n");
                out.flush();
                status("网络接收中（仅本机定向消息）");
                while (running) {
                    String line;
                    try {
                        line = in.readLine();
                    } catch (java.net.SocketTimeoutException e) {
                        continue;
                    }
                    if (line == null) {
                        break;
                    }
                    if (line.isEmpty() || line.charAt(0) == '#') {
                        continue;
                    }
                    RecordEntry entry = AprsRecordParser.parse(line, "网络", own, true,
                            Prefs.acceptOtherSsid(p));
                    if (entry != null) {
                        RecordStore.add(context, entry);
                        if (listener != null) {
                            listener.onRecord(entry);
                        }
                    }
                }
            } catch (Exception e) {
                if (running) {
                    status("网络接收断开，稍后重连");
                }
            } finally {
                closeSocket();
            }
            if (running) {
                sleep(8000);
            }
        }
    }

    private void closeSocket() {
        Socket s = socket;
        socket = null;
        if (s != null) {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void status(String text) {
        if (listener != null) {
            listener.onStatus(text);
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
