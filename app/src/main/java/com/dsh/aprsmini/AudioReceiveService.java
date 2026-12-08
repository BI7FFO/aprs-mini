package com.dsh.aprsmini;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground microphone service: keeps AFSK reception running in background. */
public class AudioReceiveService extends Service {

    public static final String ACTION_START = "com.dsh.aprsmini.AUDIO_RX_START";
    public static final String ACTION_STOP = "com.dsh.aprsmini.AUDIO_RX_STOP";
    public static final String ACTION_LEVEL = "com.dsh.aprsmini.AUDIO_RX_LEVEL";
    public static final String ACTION_STATE = "com.dsh.aprsmini.AUDIO_RX_STATE";
    public static final String EXTRA_LEVEL = "level";
    public static final String EXTRA_RUNNING = "running";
    public static final String EXTRA_MESSAGE = "message";

    private static final String CHANNEL = "aprs_audio_rx";
    private static final int NOTIFICATION_ID = 2201;
    /** A lost microphone (call, another recorder) is usually transient. */
    private static final int MAX_RETRIES = 6;

    /** Lets {@link KeepAliveReceiver} skip services that are already alive. */
    private static volatile boolean running;

    static boolean isRunning() {
        return running;
    }

    private AudioRx receiver;
    private boolean started;
    private ExecutorService packetExecutor;
    private Handler main;
    private int retries;

    @Override
    public void onCreate() {
        super.onCreate();
        main = new Handler(Looper.getMainLooper());
        createChannel();
        packetExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "aprs-audio-packets");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (Prefs.servicesSuspended(Prefs.sp(this))) {
            // A sticky restart after the user swiped the app away: stay down.
            stopEverything();
            return START_NOT_STICKY;
        }
        if (ACTION_STOP.equals(action)) {
            stopEverything();
            return START_NOT_STICKY;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            broadcastState(false, "麦克风未授权，无法后台解析");
            return START_NOT_STICKY;
        }
        SharedPreferences prefs = Prefs.sp(this);
        if (!KeepAlive.audioWanted(prefs)) {
            // The user switched audio parsing (and iGate) off while this service
            // was still alive. START_STICKY would otherwise resurrect it and keep
            // the microphone foreground notification around for nothing.
            stopEverything();
            return START_NOT_STICKY;
        }
        startForegroundCompat();
        KeepAlive.arm(this);
        reapplyRootKeepAlive();
        startReceiver();
        broadcastState(true, "音频后台解析中");
        return START_STICKY;
    }

    /** See BeaconService.reapplyRootKeepAlive(). */
    private void reapplyRootKeepAlive() {
        SharedPreferences prefs = Prefs.sp(this);
        if (!Prefs.getBool(prefs, Prefs.ROOT_GRANTED, false)) {
            return;
        }
        final Context app = getApplicationContext();
        new Thread(() -> RootHelper.applyKeepAlive(app, false), "aprs-root-apply").start();
    }

    private void startReceiver() {
        if (started) {
            return;
        }
        try {
            receiver = new AudioRx(this, new AudioRx.Listener() {
                @Override
                public void onLevel(float level) {
                    Intent i = new Intent(ACTION_LEVEL);
                    i.setPackage(getPackageName());
                    i.putExtra(EXTRA_LEVEL, level);
                    sendBroadcast(i);
                }

                @Override
                public void onPacket(String tnc2) {
                    // A decoded packet proves the microphone is healthy again.
                    retries = 0;
                    // Decode thread must return immediately.  Uploads, record
                    // writes and reply scheduling run on a separate thread so
                    // a slow disk/network cannot overflow the audio buffer.
                    ExecutorService executor = packetExecutor;
                    if (executor != null) {
                        executor.execute(() -> handlePacket(tnc2));
                    }
                }

                @Override
                public void onError(String message) {
                    Handler h = main;
                    if (h != null) {
                        h.post(() -> scheduleRetry(message));
                    }
                }
            });
            receiver.start();
            started = true;
        } catch (RuntimeException e) {
            scheduleRetry(e.getMessage());
        }
    }

    /**
     * Retry a transient microphone failure instead of killing the service.
     * Only giving up (or the feature being switched off) ends the foreground
     * notification and the service itself.
     */
    private void scheduleRetry(String message) {
        SharedPreferences prefs = Prefs.sp(this);
        if (!KeepAlive.audioWanted(prefs)) {
            broadcastState(false, message);
            return;
        }
        if (retries >= MAX_RETRIES) {
            broadcastState(false, message + "（连续重试 " + MAX_RETRIES + " 次仍失败）");
            return;
        }
        stopReceiver();
        retries++;
        long delay = Math.min(30000L, 2000L * retries);
        broadcastState(true, message + "，" + (delay / 1000) + " 秒后重试（"
                + retries + "/" + MAX_RETRIES + "）");
        Handler h = main;
        if (h != null) {
            h.postDelayed(this::startReceiver, delay);
        }
    }

    private void handlePacket(String tnc2) {
        if (IgateRemoteControl.isControlMessage(this, tnc2)) {
            // Control stays local: record it, acknowledge/reply over RF, but
            // never upload it to APRS-IS or let AutoReply echo the code.
            IgateRemoteControl.handleReceived(this, tnc2, "音频");
            recordAudioPacket(tnc2);
            return;
        }
        IgateUploader.handleReceived(this, tnc2);
        recordAudioPacket(tnc2);
        AutoReplyHelper.handleReceived(this, tnc2, "音频");
    }

    private void recordAudioPacket(String tnc2) {
        SharedPreferences p = Prefs.sp(this);
        String own = AprsPacket.source(Prefs.callsign(p), Prefs.ssidText(p));
        RecordEntry entry = AprsRecordParser.parse(tnc2, "音频", "", false);
        if (entry != null) {
            boolean nonOwnMessage = "定向消息".equals(entry.type)
                    && !own.equalsIgnoreCase(entry.to);
            if (!Prefs.parseOnlyOwnMessagesEnabled(p) || !nonOwnMessage) {
                RecordStore.add(this, entry);
            }
        }
    }

    private void startForegroundCompat() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        running = true;
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("APRS 音频后台解析中")
                .setContentText("麦克风 AFSK 1200 接收；打开应用可停止")
                .setContentIntent(content)
                .setOngoing(true)
                .build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(
                Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL,
                "APRS 音频接收", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("后台解析 APRS AFSK 音频");
        nm.createNotificationChannel(channel);
    }

    private void broadcastState(boolean isRunning, String message) {
        Intent i = new Intent(ACTION_STATE);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_RUNNING, isRunning);
        i.putExtra(EXTRA_MESSAGE, message);
        sendBroadcast(i);
        if (!isRunning) {
            stopEverything();
        }
    }

    /** Terminal shutdown: notification, receiver, retry timer and watchdog. */
    private void stopEverything() {
        running = false;
        retries = 0;
        Handler h = main;
        if (h != null) {
            h.removeCallbacksAndMessages(null);
        }
        stopReceiver();
        stopForeground(true);
        KeepAlive.sync(this);
        stopSelf();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Swipe-away means "close the app", hard: drop the notification, stop
        // the service, then kill the process so nothing (root daemon included)
        // can keep it alive.
        stopForeground(true);
        stopSelf();
        KeepAlive.suspendAndKill(this);
        super.onTaskRemoved(rootIntent);
    }

    private void stopReceiver() {
        started = false;
        if (receiver != null) {
            receiver.stop();
            receiver = null;
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        Handler h = main;
        if (h != null) {
            h.removeCallbacksAndMessages(null);
        }
        stopReceiver();
        ExecutorService executor = packetExecutor;
        packetExecutor = null;
        if (executor != null) {
            executor.shutdownNow();
        }
        // Resurrect after an unexpected kill; stay quiet after a real stop.
        KeepAlive.sync(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
