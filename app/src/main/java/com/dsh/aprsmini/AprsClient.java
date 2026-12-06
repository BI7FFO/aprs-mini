package com.dsh.aprsmini;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Minimal APRS-IS client: connect, verify login, send one TNC2 line, close. */
public final class AprsClient {

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int LOGIN_TIMEOUT_MS = 12000;

    private AprsClient() {
    }

    public static class AprsException extends Exception {
        public AprsException(String message) {
            super(message);
        }

        public AprsException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static void sendBeacon(String host, int port, String loginCall, int passcode,
                                  String packet) throws AprsException {
        Session session = connectAndLogin(host, port, loginCall, passcode);
        try {
            session.write(packet);
            session.drainBriefly();
        } finally {
            session.close();
        }
    }

    public static void testLogin(String host, int port, String loginCall, int passcode)
            throws AprsException {
        connectAndLogin(host, port, loginCall, passcode).close();
    }

    private static Session connectAndLogin(String host, int port, String loginCall, int passcode)
            throws AprsException {
        String cleanHost = host == null ? "" : host.trim();
        if (cleanHost.isEmpty()) {
            throw new AprsException("服务器地址不能为空");
        }
        if (port < 1 || port > 65535) {
            throw new AprsException("服务器端口无效");
        }
        if (loginCall == null || loginCall.isEmpty()) {
            throw new AprsException("呼号尚未设置");
        }

        Socket socket = new Socket();
        try {
            socket.setTcpNoDelay(true);
            socket.connect(new InetSocketAddress(cleanHost, port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(LOGIN_TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(
                    socket.getOutputStream(), StandardCharsets.UTF_8));

            String login = "user " + loginCall + " pass " + passcode
                    + " vers APRSMini 1.0\r\n";
            out.write(login);
            out.flush();

            long deadline = System.currentTimeMillis() + LOGIN_TIMEOUT_MS;
            boolean loggedIn = false;
            while (System.currentTimeMillis() < deadline) {
                int remaining = (int) Math.max(500L, deadline - System.currentTimeMillis());
                socket.setSoTimeout(remaining);
                String line;
                try {
                    line = in.readLine();
                } catch (SocketTimeoutException e) {
                    break;
                }
                if (line == null) {
                    throw new AprsException("服务器在登录完成前断开了连接");
                }
                String lower = line.toLowerCase(Locale.US);
                if (lower.contains("logresp")) {
                    if (lower.contains("unverified")) {
                        throw new AprsException("APRS-IS 登录未通过：验证码不匹配");
                    }
                    if (lower.contains("verified")) {
                        loggedIn = true;
                        break;
                    }
                }
                if (lower.contains("invalid") || lower.contains("login failed")
                        || lower.contains("too many")) {
                    throw new AprsException("APRS-IS 拒绝登录：" + trimForDisplay(line));
                }
            }
            if (!loggedIn) {
                throw new AprsException("APRS-IS 登录超时，服务器未返回验证结果");
            }
            return new Session(socket, in, out);
        } catch (UnknownHostException e) {
            closeQuietly(socket);
            throw new AprsException("无法解析服务器地址：" + cleanHost, e);
        } catch (ConnectException e) {
            closeQuietly(socket);
            throw new AprsException("无法连接 " + cleanHost + ":" + port, e);
        } catch (SocketTimeoutException e) {
            closeQuietly(socket);
            throw new AprsException("连接或登录超时", e);
        } catch (AprsException e) {
            closeQuietly(socket);
            throw e;
        } catch (IOException e) {
            closeQuietly(socket);
            throw new AprsException("网络错误：" + safeMessage(e), e);
        } catch (SecurityException e) {
            closeQuietly(socket);
            throw new AprsException("网络权限被拒绝", e);
        }
    }

    private static String safeMessage(Throwable e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }

    private static String trimForDisplay(String line) {
        String s = line.trim();
        return s.length() > 100 ? s.substring(0, 100) + "…" : s;
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private static final class Session {
        private final Socket socket;
        private final BufferedReader in;
        private final BufferedWriter out;

        Session(Socket socket, BufferedReader in, BufferedWriter out) {
            this.socket = socket;
            this.in = in;
            this.out = out;
        }

        void write(String packet) throws AprsException {
            try {
                out.write(packet);
                out.write("\r\n");
                out.flush();
            } catch (IOException e) {
                throw new AprsException("发送分组失败：" + safeMessage(e), e);
            }
        }

        /**
         * Give the server a brief chance to report an immediate rejection.
         * Absence of an error line is not a delivery acknowledgement.
         */
        void drainBriefly() throws AprsException {
            try {
                socket.setSoTimeout(650);
                String line = in.readLine();
                if (line == null) {
                    // TCP flush already succeeded. APRS-IS does not acknowledge
                    // each packet, and a test/relay server may close right away.
                    return;
                }
                String lower = line.toLowerCase(Locale.US);
                if (lower.contains("invalid") || lower.contains("too many")
                        || lower.contains("reject")) {
                    throw new AprsException("服务器拒收：" + trimForDisplay(line));
                }
            } catch (SocketTimeoutException ignored) {
                // Normal: APRS-IS does not acknowledge every packet.
            } catch (IOException ignored) {
                // The packet was already flushed; do not turn a read-side
                // timeout into a false negative.
            }
        }

        void close() {
            try {
                in.close();
            } catch (IOException ignored) {
            }
            try {
                out.close();
            } catch (IOException ignored) {
            }
            closeQuietly(socket);
        }
    }
}
