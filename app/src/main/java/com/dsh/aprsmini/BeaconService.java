package com.dsh.aprsmini;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Foreground timer service with its own wall-clock scheduler. While the timer
 * is enabled it holds a partial wake lock and runs a Handler deadline, so it
 * does not depend on AlarmManager/exact-alarm permission.
 */
public class BeaconService extends Service {

    private static final String TAG = "AprsMiniService";
    public static final String ACTION_START = "com.dsh.aprsmini.START_TIMER";
    public static final String ACTION_STOP = "com.dsh.aprsmini.STOP_TIMER";
    public static final String ACTION_RELOAD = "com.dsh.aprsmini.RELOAD_TIMER";
    public static final String ACTION_STATE = "com.dsh.aprsmini.TIMER_STATE";
    public static final String EXTRA_RUNNING = "running";
    public static final String EXTRA_NEXT_AT = "next_at";
    public static final String EXTRA_DETAIL = "detail";

    private static final int NOTIFICATION_ID = 41;
    private static final String CHANNEL_ID = "beacon_timer";
    private static final int REQUEST_OPEN = 4101;
    private static final int REQUEST_STOP = 4103;

    /** Lets {@link KeepAliveReceiver} skip services that are already alive. */
    private static volatile boolean running;

    static boolean isRunning() {
        return running;
    }

    private SharedPreferences prefs;
    private Handler handler;
    private Runnable tickRunnable;
    private PowerManager.WakeLock timerWakeLock;
    private boolean foregroundStarted;
    private boolean stopping;
    private long nextAt;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = Prefs.sp(this);
        handler = new Handler(Looper.getMainLooper());
        tickRunnable = this::onTimerTick;
        createChannel();
        startForegroundCompat(buildNotification("正在准备定时发送…"));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (prefs != null && Prefs.servicesSuspended(prefs)) {
            // A sticky restart after the user swiped the app away: stay down.
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!ACTION_STOP.equals(action)) {
            reapplyRootKeepAlive();
        }
        if (ACTION_STOP.equals(action)) {
            if (Prefs.igateEnabled(prefs)) {
                updateNotification("iGate 已启用，定时发送不能停止");
                return START_STICKY;
            }
            stopTimer();
            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action)) {
            stopping = false;
            prefs.edit().putBoolean(Prefs.TIMER_ENABLED, true).apply();
            ensureForeground(buildNotification("定时发送已开启"));
            acquireTimerWakeLock();
            long intervalMs = intervalSeconds() * 1000L;
            long now = System.currentTimeMillis();
            long existing = prefs.getLong(Prefs.NEXT_SEND_AT, 0L);
            nextAt = existing > now ? existing : now + intervalMs;
            scheduleAt(nextAt);
            KeepAlive.arm(this);
            return START_STICKY;
        }

        if (ACTION_RELOAD.equals(action)) {
            stopping = false;
            if (!prefs.getBoolean(Prefs.TIMER_ENABLED, false)) {
                stopSelf();
                return START_NOT_STICKY;
            }
            ensureForeground(buildNotification("定时发送已更新"));
            acquireTimerWakeLock();
            nextAt = System.currentTimeMillis() + intervalSeconds() * 1000L;
            scheduleAt(nextAt);
            KeepAlive.arm(this);
            return START_STICKY;
        }

        // START_STICKY restart with a null intent, or an unexpected action.
        stopping = false;
        if (!prefs.getBoolean(Prefs.TIMER_ENABLED, false)) {
            stopForeground(true);
            running = false;
            KeepAlive.sync(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureForeground(buildNotification("定时发送运行中"));
        acquireTimerWakeLock();
        long intervalMs = intervalSeconds() * 1000L;
        long now = System.currentTimeMillis();
        long existing = prefs.getLong(Prefs.NEXT_SEND_AT, 0L);
        nextAt = existing > now ? existing : now + intervalMs;
        scheduleAt(nextAt);
        KeepAlive.arm(this);
        return START_STICKY;
    }

    /**
     * With a remembered root grant, refresh the system power whitelist and the
     * active standby bucket; the call itself is throttled inside RootHelper.
     */
    private void reapplyRootKeepAlive() {
        if (prefs == null || !Prefs.getBool(prefs, Prefs.ROOT_GRANTED, false)) {
            return;
        }
        final Context app = getApplicationContext();
        new Thread(() -> RootHelper.applyKeepAlive(app, false), "aprs-root-apply").start();
    }

    private long intervalSeconds() {
        try {
            return TimeInterval.parseSeconds(Prefs.igateEnabled(prefs)
                    ? Prefs.igateInterval(prefs) : Prefs.interval(prefs));
        } catch (IllegalArgumentException e) {
            return 60L;
        }
    }

    private void scheduleAt(long at) {
        if (handler == null || stopping) {
            return;
        }
        handler.removeCallbacks(tickRunnable);
        long now = System.currentTimeMillis();
        if (at <= now) {
            at = now + intervalSeconds() * 1000L;
        }
        nextAt = at;
        prefs.edit().putLong(Prefs.NEXT_SEND_AT, at).apply();
        handler.postDelayed(tickRunnable, Math.max(0L, at - now));
        String detail = buildNextText();
        updateNotification(detail);
        broadcastState(true, at, detail);
    }

    private void onTimerTick() {
        if (!prefs.getBoolean(Prefs.TIMER_ENABLED, false) || stopping) {
            stopTimer();
            return;
        }
        long intervalMs = intervalSeconds() * 1000L;
        long now = System.currentTimeMillis();
        long planned = nextAt;
        long next = planned + intervalMs;
        if (next <= now) {
            // The process was delayed past a whole interval; do not burst-send
            // the missed periods, resume on the current cadence.
            next = now + intervalMs;
        }
        nextAt = next;
        prefs.edit().putLong(Prefs.NEXT_SEND_AT, next).apply();
        handler.postDelayed(tickRunnable, Math.max(0L, next - System.currentTimeMillis()));
        updateNotification("正在发送定时信标…");
        broadcastState(true, next, buildNextText());
        runTimerBeacon();
    }

    private void runTimerBeacon() {
        if (BeaconSender.isBusy()) {
            String detail = "上一次发送仍在进行，本周期未发送";
            updateNotification(detail);
            broadcastState(true, prefs.getLong(Prefs.NEXT_SEND_AT, 0L), detail);
            return;
        }
        BeaconSender.send(this, true, result -> {
            String detail;
            if (result.skipped) {
                detail = shortText(result.message);
            } else if (result.ok) {
                detail = "发送成功 · " + shortText(firstLine(result.message));
            } else {
                detail = shortText(result.message);
            }
            Prefs.setLastStatus(prefs, result.message);
            updateNotification(detail);
            broadcastState(true, prefs.getLong(Prefs.NEXT_SEND_AT, 0L), detail);
        });
    }

    private void stopTimer() {
        stopping = true;
        prefs.edit().putBoolean(Prefs.TIMER_ENABLED, false)
                .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
        if (handler != null) {
            handler.removeCallbacks(tickRunnable);
        }
        releaseTimerWakeLock();
        broadcastState(false, 0L, "定时发送已停止");
        stopForeground(true);
        foregroundStarted = false;
        running = false;
        KeepAlive.sync(this);
        stopSelf();
    }

    private String buildNextText() {
        long next = prefs.getLong(Prefs.NEXT_SEND_AT, 0L);
        String nextText = next <= 0 ? "—" : formatTime(next);
        String last = shortText(Prefs.lastStatus(prefs));
        return "下次 " + nextText + " · " + last;
    }

    private void broadcastState(boolean running, long nextAtValue, String detail) {
        try {
            Intent i = new Intent(ACTION_STATE);
            i.setPackage(getPackageName());
            i.putExtra(EXTRA_RUNNING, running);
            i.putExtra(EXTRA_NEXT_AT, nextAtValue);
            i.putExtra(EXTRA_DETAIL, detail);
            sendBroadcast(i);
        } catch (RuntimeException e) {
            Log.w(TAG, "state broadcast failed", e);
        }
    }

    private void ensureForeground(Notification notification) {
        if (!foregroundStarted) {
            startForegroundCompat(notification);
        } else {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIFICATION_ID, notification);
            }
        }
    }

    private void startForegroundCompat(Notification notification) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
                if (LocationHelper.hasAny(this)) {
                    type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
                }
                startForeground(NOTIFICATION_ID, notification, type);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            foregroundStarted = true;
            running = true;
        } catch (RuntimeException e) {
            Log.e(TAG, "startForeground failed", e);
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(NOTIFICATION_ID, notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
                    foregroundStarted = true;
                    running = true;
                } else {
                    throw e;
                }
            } catch (RuntimeException e2) {
                Log.e(TAG, "startForeground fallback failed", e2);
                stopSelf();
            }
        }
    }

    private void updateNotification(String text) {
        if (stopping) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null || !foregroundStarted) {
            return;
        }
        try {
            nm.notify(NOTIFICATION_ID, buildNotification(text));
        } catch (RuntimeException e) {
            Log.w(TAG, "notify failed", e);
        }
    }

    private Notification buildNotification(String text) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
            b.setPriority(Notification.PRIORITY_LOW);
        }
        b.setSmallIcon(R.drawable.ic_stat_beacon)
                .setContentTitle("APRS 定时发送")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openIntent())
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "停止", stopIntent()).build());
        return b.build();
    }

    private PendingIntent openIntent() {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(this, REQUEST_OPEN, i, flags);
    }

    private PendingIntent stopIntent() {
        Intent i = new Intent(this, BeaconService.class).setAction(ACTION_STOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            return PendingIntent.getForegroundService(this, REQUEST_STOP, i, flags);
        }
        return PendingIntent.getService(this, REQUEST_STOP, i, flags);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "定时信标",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("定时发送 APRS 位置信标时显示的状态通知");
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(channel);
    }

    private void acquireTimerWakeLock() {
        if (timerWakeLock != null && timerWakeLock.isHeld()) {
            return;
        }
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) {
                return;
            }
            timerWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                    "APRSMini:timer");
            timerWakeLock.setReferenceCounted(false);
            timerWakeLock.acquire();
        } catch (RuntimeException e) {
            Log.w(TAG, "timer wakelock failed", e);
        }
    }

    private void releaseTimerWakeLock() {
        try {
            if (timerWakeLock != null && timerWakeLock.isHeld()) {
                timerWakeLock.release();
            }
        } catch (RuntimeException ignored) {
        }
    }

    private String formatTime(long at) {
        return new SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new Date(at));
    }

    private static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        int idx = s.indexOf('\n');
        return idx >= 0 ? s.substring(0, idx) : s;
    }

    private static String shortText(String s) {
        String t = firstLine(s);
        if (t.length() > 110) {
            return t.substring(0, 110) + "…";
        }
        return t;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Swipe-away = close the app, hard: stop the timer, drop the
        // notification, then kill the process. Saved settings survive, so the
        // next launch resumes the configured schedule.
        stopping = true;
        running = false;
        if (handler != null) {
            handler.removeCallbacks(tickRunnable);
        }
        releaseTimerWakeLock();
        stopForeground(true);
        foregroundStarted = false;
        stopSelf();
        KeepAlive.suspendAndKill(this);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        stopping = true;
        running = false;
        if (handler != null) {
            handler.removeCallbacks(tickRunnable);
        }
        releaseTimerWakeLock();
        // Vendor reapers usually SIGKILL (no onDestroy), so the routine watchdog
        // is what brings us back; this just keeps the alarm in sync on a clean
        // stop. A user-initiated stop already cleared TIMER_ENABLED.
        KeepAlive.sync(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
