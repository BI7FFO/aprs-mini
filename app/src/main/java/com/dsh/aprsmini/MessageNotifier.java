package com.dsh.aprsmini;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

import java.util.concurrent.atomic.AtomicInteger;

/** System notification for a directed APRS message. */
final class MessageNotifier {

    private static final String CHANNEL = "aprs_messages";
    private static final AtomicInteger NEXT_ID = new AtomicInteger(3000);

    private MessageNotifier() {
    }

    static void notifyReceived(Context context, String from, String text) {
        if (context == null || !Prefs.msgNotifyEnabled(Prefs.sp(context))) {
            return;
        }
        MainActivity active = MainActivity.foregroundActivity();
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (active != null && (power == null || power.isInteractive())) {
            String sender = from == null ? "" : from.trim();
            String body = text == null ? "" : text.trim();
            active.runOnUiThread(() -> active.showInAppMessage(sender, body));
            return;
        }
        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 24 && !nm.areNotificationsEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL, "APRS 短信", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("收到发给本机的 APRS 定向短信");
            nm.createNotificationChannel(channel);
        }

        int id = NEXT_ID.incrementAndGet();
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String sender = from == null || from.trim().isEmpty() ? "未知发件人" : from.trim();
        String body = text == null ? "" : text.trim();

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL)
                : new Notification.Builder(context);
        builder.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(sender)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setPriority(Notification.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(content)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis());
        try {
            nm.notify(id, builder.build());
        } catch (RuntimeException ignored) {
        }
    }
}
