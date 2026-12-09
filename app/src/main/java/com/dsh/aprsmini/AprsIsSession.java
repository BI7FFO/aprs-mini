package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * One long-lived APRS-IS connection shared by everything in the process.
 *
 * <p>Before this class every outgoing packet opened its own socket: connect,
 * log in, write one line, wait, close. Beacons, messages and iGate uploads each
 * paid a full TCP and login round trip, and the receive side held a second
 * connection. This session keeps a single verified connection instead: the
 * reader thread feeds inbound lines to a listener, and any thread can write a
 * packet without owning the socket.
 *
 * <p>The session logs in as the station's own {@code CALL-SSID}, which is what
 * makes APRS-IS deliver messages addressed to that station without a server
 * side filter.
 */
public final class AprsIsSession {

    /** Receives inbound lines and connection state changes. */
    public interface Listener {
        void onLine(String tnc2);

        void onState(boolean connected, String detail);
    }

    public static class AprsException extends Exception {
        public AprsException(String message) {
            super(message);
        }

        public AprsException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int LOGIN_TIMEOUT_MS = 12000;
    private static final int READ_TIMEOUT_MS = 120000;
    private static final int MAX_READ_TIMEOUTS = 3;
    private static final long IDLE_WITHOUT_LISTENER_MS = 15 * 60 * 1000L;

    private static volatile AprsIsSession instance;

    private final Context context;
    private final Object lock = new Object();

    private volatile boolean wanted;
    private volatile boolean connected;
    private volatile Listener listener;
    private volatile String lastError;

    private Socket socket;
    private BufferedReader reader;
    private BufferedWriter writer;
    private volatile Thread worker;
    private volatile long generation;
    private long lastUsedAt;

    private AprsIsSession(Context context) {
        this.context = context.getApplicationContext();
        this.lastUsedAt = System.currentTimeMillis();
    }

    public static AprsIsSession get(Context context) {
        AprsIsSession local = instance;
        if (local == null) {
            synchronized (AprsIsSession.class) {
                local = instance;
                if (local == null) {
                    local = new AprsIsSession(context);
                    instance = local;
                }
            }
        }
        return local;
    }

    public void setListener(Listener value) {
        listener = value;
        lastUsedAt = System.currentTimeMillis();
    }

    public boolean isConnected() {
        return connected;
    }

    /** Starts the keep-alive worker if it is not running. Idempotent. */
    public void start() {
        lastUsedAt = System.currentTimeMillis();
        synchronized (lock) {
            if (wanted) {
                return;
            }
            wanted = true;
            final long token = ++generation;
            worker = new Thread(() -> run(token), "aprs-is-session");
            worker.setDaemon(true);
            worker.start();
        }
    }

    /** Reconnects so a login filter added or removed by iGate takes effect. */
    public void reconnect() {
        stop();
        start();
    }

    /** Drops the connection and stops reconnecting. */
    public void stop() {
        Thread thread;
        synchronized (lock) {
            wanted = false;
            generation++;
            thread = worker;
            worker = null;
            closeLocked();
        }
        if (thread != null) {
            thread.interrupt();
        }
    }

    /**
     * Writes one TNC2 packet, waiting for the session to be connected.
     *
     * @throws AprsException when the link cannot be established in time or the
     *                       write fails
     */
    public void send(String packet, long timeoutMs) throws AprsException {
        if (packet == null || packet.trim().isEmpty()) {
            throw new AprsException("报文为空");
        }
        start();
        long deadline = System.currentTimeMillis() + Math.max(1000L, timeoutMs);
        synchronized (lock) {
            while (wanted && !connected) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) {
                    throw new AprsException(connectFailureText());
                }
                try {
                    lock.wait(Math.min(remaining, 500L));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AprsException("发送被中断");
                }
            }
            if (!connected) {
                throw new AprsException(connectFailureText());
            }
            try {
                writer.write(packet);
                writer.write("\r\n");
                writer.flush();
                lastUsedAt = System.currentTimeMillis();
            } catch (IOException e) {
                closeLocked();
                throw new AprsException("发送失败：" + safeMessage(e), e);
            }
        }
    }

    /**
     * Writes without waiting for a connection. Used by the iGate path, which
     * must never block the audio thread; a dropped packet simply stays local.
     */
    public boolean trySend(String packet) {
        if (packet == null || packet.trim().isEmpty()) {
            return false;
        }
        start();
        synchronized (lock) {
            if (!connected) {
                return false;
            }
            try {
                writer.write(packet);
                writer.write("\r\n");
                writer.flush();
                lastUsedAt = System.currentTimeMillis();
                return true;
            } catch (IOException e) {
                closeLocked();
                return false;
            }
        }
    }

    private void run(long token) {
        long backoffMs = 2000L;
        while (wanted && token == generation) {
            if (listener == null
                    && System.currentTimeMillis() - lastUsedAt > IDLE_WITHOUT_LISTENER_MS) {
                synchronized (lock) {
                    wanted = false;
                    closeLocked();
                }
                notifyState(false, "网络会话空闲已释放");
                return;
            }
            try {
                connect(token);
                backoffMs = 2000L;
                readLoop();
            } catch (AprsException e) {
                lastError = e.getMessage();
                notifyState(false, e.getMessage());
            } catch (Throwable t) {
                lastError = safeMessage(t);
                notifyState(false, "网络错误：" + lastError);
            } finally {
                synchronized (lock) {
                    if (token == generation) {
                        closeLocked();
                    }
                }
            }
            if (!wanted || token != generation) {
                break;
            }
            sleep(backoffMs);
            backoffMs = Math.min(backoffMs * 2, 30000L);
        }
        notifyState(false, "网络会话已停止");
    }

    /**
     * The client string APRS-IS shows in its station list; it follows the real
     * package version so the server never advertises a stale build.
     */
    private String clientVersion() {
        try {
            String name = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            if (name != null && !name.trim().isEmpty()) {
                return "APRSMini " + name.trim();
            }
        } catch (Exception ignored) {
            // Fall through: a login must never fail over a missing version.
        }
        return "APRSMini 2.3.0";
    }

    private void connect(long token) throws AprsException {
        SharedPreferences p = Prefs.sp(context);
        String call = Prefs.callsign(p).trim();
        String ssid = AprsPacket.normalizeSsid(Prefs.ssidText(p));
        String server = Prefs.server(p).trim();
        int port;
        try {
            port = Integer.parseInt(Prefs.port(p).trim());
        } catch (NumberFormatException e) {
            port = 14580;
        }
        if (call.isEmpty()) {
            throw new AprsException("网络会话等待呼号");
        }
        if (server.isEmpty()) {
            throw new AprsException("网络会话未配置服务器");
        }
        String loginCall = AprsPacket.source(call, ssid);
        int passcode = AprsPacket.passcode(call);

        notifyState(false, "网络连接中…");
        Socket s = new Socket();
        try {
            s.setTcpNoDelay(true);
            s.connect(new InetSocketAddress(server, port), CONNECT_TIMEOUT_MS);
            s.setSoTimeout(LOGIN_TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(
                    s.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(
                    s.getOutputStream(), StandardCharsets.UTF_8));
            out.write("user " + loginCall + " pass " + passcode
                    + " vers " + clientVersion() + "\r\n");
            out.flush();

            long deadline = System.currentTimeMillis() + LOGIN_TIMEOUT_MS;
            boolean verified = false;
            while (System.currentTimeMillis() < deadline) {
                int remaining = (int) Math.max(500L, deadline - System.currentTimeMillis());
                s.setSoTimeout(remaining);
                String line;
                try {
                    line = in.readLine();
                } catch (SocketTimeoutException e) {
                    break;
                }
                if (line == null) {
                    throw new AprsException("服务器在登录完成前断开");
                }
                String lower = line.toLowerCase(Locale.US);
                if (lower.contains("logresp")) {
                    if (lower.contains("unverified")) {
                        throw new AprsException("登录未通过：验证码不匹配");
                    }
                    if (lower.contains("verified")) {
                        verified = true;
                        break;
                    }
                }
                if (lower.contains("invalid") || lower.contains("login failed")
                        || lower.contains("too many")) {
                    throw new AprsException("服务器拒绝登录：" + shorten(line));
                }
            }
            if (!verified) {
                throw new AprsException("登录超时，服务器未返回验证结果");
            }
            if (Prefs.igateEnabled(p)
                    && (Prefs.igateRfTx(p) || IgateRemoteControl.enabled(p))) {
                // Ask for local-area messages so a bidirectional iGate can
                // consider them for RF; the filter is not an RF transmit.
                int km = 0;
                try {
                    String raw = Prefs.igateFilterKm(p).trim();
                    if (!raw.isEmpty()) {
                        km = Math.max(1, Math.min(1000, Integer.parseInt(raw)));
                    }
                } catch (NumberFormatException ignored) {
                }
                if (km > 0) {
                    out.write("filter m/" + km + "\r\n");
                    out.flush();
                }
            }
            s.setSoTimeout(READ_TIMEOUT_MS);
            synchronized (lock) {
                if (token != generation) {
                    closeQuietly(s);
                    throw new AprsException("会话已替换");
                }
                socket = s;
                reader = in;
                writer = out;
                connected = true;
                lastError = null;
                lock.notifyAll();
            }
            lastUsedAt = System.currentTimeMillis();
            notifyState(true, "网络已连接 · " + loginCall);
        } catch (IOException e) {
            closeQuietly(s);
            throw new AprsException("连接失败：" + safeMessage(e), e);
        } catch (AprsException e) {
            closeQuietly(s);
            throw e;
        }
    }

    private void readLoop() {
        BufferedReader in;
        synchronized (lock) {
            in = reader;
        }
        if (in == null) {
            return;
        }
        int timeouts = 0;
        while (wanted && connected) {
            String line;
            try {
                line = in.readLine();
            } catch (SocketTimeoutException e) {
                timeouts++;
                if (timeouts >= MAX_READ_TIMEOUTS) {
                    notifyState(false, "网络长时间无数据，重新连接");
                    return;
                }
                continue;
            } catch (IOException e) {
                if (wanted) {
                    notifyState(false, "网络断开：" + safeMessage(e));
                }
                return;
            }
            if (line == null) {
                if (wanted) {
                    notifyState(false, "网络断开：服务器关闭连接");
                }
                return;
            }
            timeouts = 0;
            if (line.isEmpty() || line.charAt(0) == '#') {
                continue;
            }
            lastUsedAt = System.currentTimeMillis();
            Listener l = listener;
            if (l != null) {
                l.onLine(line);
            }
        }
    }

    private String connectFailureText() {
        String error = lastError;
        if (error == null || error.trim().isEmpty()) {
            return "APRS-IS 未连接";
        }
        return error;
    }

    private void notifyState(boolean isConnected, String detail) {
        // A reconnect replaces the worker.  Ignore late notifications from an
        // older worker so its disconnect cannot overwrite the new connection.
        if (Thread.currentThread() != worker) {
            return;
        }
        Listener l = listener;
        if (l != null) {
            l.onState(isConnected, detail);
        }
    }

    private void closeLocked() {
        connected = false;
        if (socket != null) {
            closeQuietly(socket);
            socket = null;
        }
        writer = null;
        reader = null;
        lock.notifyAll();
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }

    private static String safeMessage(Throwable e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty()
                ? e.getClass().getSimpleName() : message;
    }

    private static String shorten(String line) {
        String s = line.trim();
        return s.length() > 100 ? s.substring(0, 100) + "…" : s;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
