package com.dsh.aprsmini;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * APRS message delivery: resend until the addressee acknowledges.
 *
 * <p>APRS has no transport acknowledgement. A message carries a small id
 * ({@code {ABC12}); the receiver answers with {@code :CALL-SSID:ackABC12} (or
 * {@code rejABC12}). If no reply arrives the sender retransmits - the APRS
 * Protocol Reference recommends up to five attempts.
 *
 * <p>This tracker owns one outstanding message at a time: it sends, waits
 * {@link #ACK_TIMEOUT_MS}, resends, and reports progress as package broadcasts
 * so the UI can follow along without the activity being referenced.
 */
final class MessageRetryTracker {

    public static final String ACTION_STATE = "com.dsh.aprsmini.MSG_STATE";
    public static final String EXTRA_TEXT = "text";
    public static final String EXTRA_DONE = "done";
    public static final String EXTRA_WAITING = "waiting";
    public static final String EXTRA_REMAIN = "remain";
    public static final String EXTRA_ATTEMPT = "attempt";
    public static final String EXTRA_TOTAL = "total";
    public static final String EXTRA_EXHAUSTED = "exhausted";
    public static final String EXTRA_OK = "ok";

    private static final String TAG = "AprsMiniMsg";
    private static final long ACK_TIMEOUT_MS = 30000L;
    private static final int MAX_ATTEMPTS = 5;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aprs-msg-retry");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();

    private static Pending pending;
    private static Runnable tick;
    private static int remainSeconds;

    private MessageRetryTracker() {
    }

    private static final class Pending {
        Context context;
        String to;
        String body;
        String id;
        boolean useNetwork;
        boolean useAudio;
        boolean retryEnabled;
        long waitMs;
        int maxAttempts;
        int attempts;
        Runnable timeout;
    }

    /** Starts (or restarts) delivery tracking for one outgoing message. */
    static void submit(Context context, String to, String body, String id,
                       boolean useNetwork, boolean useAudio) {
        synchronized (LOCK) {
            cancelLocked(false);
            Pending p = new Pending();
            p.context = context.getApplicationContext();
            p.to = AprsPacket.normalizeCallsign(to);
            p.body = body;
            p.id = id;
            p.useNetwork = useNetwork;
            p.useAudio = useAudio;
            android.content.SharedPreferences sp = Prefs.sp(p.context);
            p.retryEnabled = Prefs.msgRetryEnabled(sp);
            p.waitMs = Prefs.msgRetryWaitSeconds(sp) * 1000L;
            p.maxAttempts = Prefs.msgRetryAttempts(sp);
            pending = p;
        }
        attemptNext();
    }

    /** True while a message is still waiting for its ack. */
    static boolean isWaiting() {
        synchronized (LOCK) {
            return pending != null;
        }
    }

    static void cancel() {
        synchronized (LOCK) {
            cancelLocked(true);
        }
    }

    /**
     * Called for every decoded inbound message body (without the leading
     * {@code :ADDRESSEE:} part) so acks and rejections can be matched.
     */
    static void onInbound(Context context, String from, String body) {
        if (body == null) {
            return;
        }
        String lower = body.toLowerCase(Locale.US);
        boolean ack = lower.startsWith("ack");
        boolean rej = lower.startsWith("rej");
        if (!ack && !rej) {
            return;
        }
        String id = body.substring(3).trim();
        if (id.isEmpty()) {
            return;
        }
        String sender = AprsPacket.normalizeCallsign(from);
        synchronized (LOCK) {
            Pending p = pending;
            if (p == null || !p.id.equalsIgnoreCase(id)) {
                return;
            }
            if (!sender.equalsIgnoreCase(p.to)) {
                return;
            }
            boolean wasAcked = ack;
            int attempts = p.attempts;
            cancelLocked(false);
            String text = wasAcked
                    ? "已收到对方回执，消息投递成功（第 " + attempts + " 次发出）。"
                    : "对方拒绝接收（rej），已停止重发。";
            broadcast(context, text, true, wasAcked);
        }
    }

    private static void attemptNext() {
        final Pending p;
        synchronized (LOCK) {
            p = pending;
            if (p == null) {
                return;
            }
            p.attempts++;
            if (p.attempts > p.maxAttempts) {
                cancelLocked(false);
                broadcastExhausted(p.context);
                return;
            }
        }

        final int attempt = p.attempts;
        final boolean retryEnabled = p.retryEnabled;
        String text = !retryEnabled
                ? "已发出（未启用重传，不等待回执）。"
                : attempt == 1
                ? "已发出，等待对方回执（" + (p.waitMs / 1000) + " 秒内）。"
                : "未收到回执，第 " + attempt + "/" + p.maxAttempts + " 次重发…";
        broadcast(p.context, text, false, false);

        EXECUTOR.execute(() -> {
            MessageSender.Result result = MessageSender.send(
                    p.context, p.to, p.body, p.useNetwork, p.useAudio, p.id);
            synchronized (LOCK) {
                if (pending != p) {
                    return;   // cancelled or acknowledged while sending
                }
                if (!result.ok && attempt >= p.maxAttempts) {
                    cancelLocked(false);
                    broadcastExhausted(p.context);
                    return;
                }
            }
            if (!result.ok) {
                // Transport refused this attempt; the beat below retries.
                broadcast(p.context, "第 " + attempt + " 次发送失败：" + result.message, false, false);
            }
            if (!retryEnabled) {
                synchronized (LOCK) {
                    if (pending == p) {
                        cancelLocked(false);
                    }
                }
                broadcast(p.context, "已发出（未启用重传，不等待回执）。", true, result.ok);
                return;
            }
            scheduleTimeout(p, attempt);
        });
    }

    private static void scheduleTimeout(final Pending p, final int attempt) {
        synchronized (LOCK) {
            if (pending != p) {
                return;
            }
            if (p.timeout != null) {
                MAIN.removeCallbacks(p.timeout);
            }
            p.timeout = () -> {
                synchronized (LOCK) {
                    if (pending != p) {
                        return;
                    }
                    p.timeout = null;
                }
                if (attempt >= p.maxAttempts) {
                    synchronized (LOCK) {
                        if (pending != p) {
                            return;
                        }
                        cancelLocked(false);
                    }
                    broadcastExhausted(p.context);
                    return;
                }
                attemptNext();
            };
            MAIN.postDelayed(p.timeout, p.waitMs);
            startCountdown(p, attempt);
        }
    }

    private static void cancelLocked(boolean broadcastCancelled) {
        Pending p = pending;
        pending = null;
        if (p != null && p.timeout != null) {
            MAIN.removeCallbacks(p.timeout);
        }
        if (tick != null) {
            MAIN.removeCallbacks(tick);
            tick = null;
        }
    }


    /** Publishes the per-second "waiting for ack" countdown for the UI. */
    private static void startCountdown(final Pending p, final int attempt) {
        if (tick != null) {
            MAIN.removeCallbacks(tick);
        }
        remainSeconds = (int) (p.waitMs / 1000);
        tick = new Runnable() {
            @Override
            public void run() {
                synchronized (LOCK) {
                    if (pending != p) {
                        return;
                    }
                    if (remainSeconds > 0) {
                        remainSeconds--;
                    }
                }
                broadcastWaiting(p.context, remainSeconds, attempt, p.maxAttempts);
                if (remainSeconds > 0) {
                    MAIN.postDelayed(this, 1000L);
                }
            }
        };
        broadcastWaiting(p.context, remainSeconds, attempt, p.maxAttempts);
        MAIN.postDelayed(tick, 1000L);
    }

    private static void broadcastWaiting(Context context, int remain, int attempt, int total) {
        try {
            Intent intent = new Intent(ACTION_STATE);
            intent.setPackage(context.getPackageName());
            intent.putExtra(EXTRA_WAITING, true);
            intent.putExtra(EXTRA_REMAIN, remain);
            intent.putExtra(EXTRA_ATTEMPT, attempt);
            intent.putExtra(EXTRA_TOTAL, total);
            context.sendBroadcast(intent);
        } catch (RuntimeException e) {
            Log.w(TAG, "countdown broadcast failed", e);
        }
    }
    private static void broadcastExhausted(Context context) {
        try {
            Intent intent = new Intent(ACTION_STATE);
            intent.setPackage(context.getPackageName());
            intent.putExtra(EXTRA_TEXT, "重传次数耗尽");
            intent.putExtra(EXTRA_EXHAUSTED, true);
            intent.putExtra(EXTRA_DONE, true);
            context.sendBroadcast(intent);
        } catch (RuntimeException e) {
            Log.w(TAG, "exhausted broadcast failed", e);
        }
    }

    private static void broadcast(Context context, String text, boolean done, boolean ok) {
        try {
            Intent intent = new Intent(ACTION_STATE);
            intent.setPackage(context.getPackageName());
            intent.putExtra(EXTRA_TEXT, text);
            intent.putExtra(EXTRA_DONE, done);
            intent.putExtra(EXTRA_OK, ok);
            context.sendBroadcast(intent);
        } catch (RuntimeException e) {
            Log.w(TAG, "broadcast failed", e);
        }
    }
}
