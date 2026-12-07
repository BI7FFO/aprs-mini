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
import android.os.IBinder;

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

    private AudioRx receiver;
    private boolean started;
    private ExecutorService packetExecutor;

    @Override
    public void onCreate() {
        super.onCreate();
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
        if (ACTION_STOP.equals(action)) {
            stopReceiver();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            broadcastState(false, "麦克风未授权，无法后台解析");
            stopSelf();
            return START_NOT_STICKY;
        }
        SharedPreferences prefs = Prefs.sp(this);
        if (!Prefs.audioParse(prefs) && !Prefs.igateEnabled(prefs)) {
            // The user switched audio parsing (and iGate) off while this service
            // was still alive. START_STICKY would otherwise resurrect it and keep
            // the microphone foreground notification around for nothing.
            stopReceiver();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        startForegroundCompat();
        if (!started) {
            started = true;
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
                    broadcastState(false, message);
                }
            });
            receiver.start();
        }
        broadcastState(true, "音频后台解析中");
        return START_STICKY;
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

    private void broadcastState(boolean running, String message) {
        Intent i = new Intent(ACTION_STATE);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_RUNNING, running);
        i.putExtra(EXTRA_MESSAGE, message);
        sendBroadcast(i);
        if (!running) {
            stopReceiver();
            stopForeground(true);
            stopSelf();
        }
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
        stopReceiver();
        ExecutorService executor = packetExecutor;
        packetExecutor = null;
        if (executor != null) {
            executor.shutdownNow();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
