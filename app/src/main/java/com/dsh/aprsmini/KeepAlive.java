package com.dsh.aprsmini;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

/**
 * Alarm-backed watchdog for the two foreground services.
 *
 * <p>Foreground services still get reaped by aggressive vendor power managers
 * (ColorOS/HyperOS/EMUI). Alarms are owned by the system and survive process
 * death, so a single inexact wakeup re-arms itself and restarts whatever the
 * user had turned on. Only a user force-stop clears them.</p>
 *
 * <p>Keeping this cheap matters: {@code setAndAllowWhileIdle} is allowed to be
 * deferred by Doze, so one wakeup every few minutes costs almost nothing while
 * giving a bounded recovery window.</p>
 */
public final class KeepAlive {

    private static final String TAG = "AprsMiniKeepAlive";

    /** Broadcast handled by {@link KeepAliveReceiver}. */
    public static final String ACTION_WATCHDOG = "com.dsh.aprsmini.WATCHDOG";

    /** How often the watchdog checks that the services are still alive. */
    static final long INTERVAL_MS = 5 * 60 * 1000L;

    private static final int REQUEST_CODE = 9001;

    private KeepAlive() {
    }

    /** True when at least one feature needs a foreground service to stay up. */
    static boolean needed(Context context) {
        SharedPreferences p = Prefs.sp(context);
        if (Prefs.servicesSuspended(p)) {
            // The user swiped the app out of recents: treat that as "close"
            // and stop reviving anything until the app is opened again.
            return false;
        }
        return Prefs.timerEnabled(p) || audioWanted(p);
    }

    /**
     * Called from {@code onTaskRemoved}: cancel the watchdog so neither the
     * alarm nor the root daemon restarts a service the user just dismissed.
     */
    static void suspend(Context context) {
        Prefs.sp(context).edit().putBoolean(Prefs.SUSPENDED, true).apply();
        cancel(context);
    }

    /**
     * Swipe-away = hard close. The flag is committed synchronously (an async
     * write could be lost if the process dies first), the watchdog is cancelled
     * and the process is killed, so no cached process, foreground notification
     * or sticky service survives - root grant included.
     */
    static void suspendAndKill(Context context) {
        Prefs.sp(context).edit().putBoolean(Prefs.SUSPENDED, true).commit();
        cancel(context);
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    /** Called when the app is opened again; clears the swipe-away state. */
    static void resume(Context context) {
        Prefs.sp(context).edit().putBoolean(Prefs.SUSPENDED, false).apply();
        sync(context);
    }

    /**
     * Mirrors {@code MainActivity.startReceiversIfNeeded()}: the microphone
     * service is only wanted when audio is actually in use or iGate needs it.
     */
    static boolean audioWanted(SharedPreferences p) {
        if (Prefs.igateEnabled(p)) {
            return true;
        }
        return Prefs.audioParse(p) && Prefs.useAudio(p);
    }

    /** Arm the watchdog when something needs it, otherwise drop it. */
    static void sync(Context context) {
        if (needed(context)) {
            arm(context);
        } else {
            cancel(context);
        }
    }

    static void arm(Context context) {
        arm(context, INTERVAL_MS);
    }

    static void arm(Context context, long delayMs) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + Math.max(1L, delayMs), pendingIntent(context));
        } catch (RuntimeException e) {
            Log.w(TAG, "watchdog arm failed", e);
        }
    }

    static void cancel(Context context) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.cancel(pendingIntent(context));
            }
            pendingIntent(context).cancel();
        } catch (RuntimeException e) {
            Log.w(TAG, "watchdog cancel failed", e);
        }
    }

    private static PendingIntent pendingIntent(Context context) {
        Intent i = new Intent(context, KeepAliveReceiver.class).setAction(ACTION_WATCHDOG);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE, i, flags);
    }

    /** Start a service as a foreground service on every supported API level. */
    static void startForegroundService(Context context, Intent intent) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    /**
     * Starts whichever foreground services the user has switched on but that
     * are not running right now. Shared by the alarm watchdog and the root
     * watchdog broadcast.
     */
    static void startNeeded(Context context) {
        SharedPreferences p = Prefs.sp(context);
        if (Prefs.timerEnabled(p) && !BeaconService.isRunning()) {
            try {
                startForegroundService(context,
                        new Intent(context, BeaconService.class)
                                .setAction(BeaconService.ACTION_START));
            } catch (RuntimeException e) {
                Log.w(TAG, "beacon start refused", e);
            }
        }
        if (audioWanted(p) && !AudioReceiveService.isRunning()) {
            try {
                startForegroundService(context,
                        new Intent(context, AudioReceiveService.class)
                                .setAction(AudioReceiveService.ACTION_START));
            } catch (RuntimeException e) {
                Log.w(TAG, "audio start refused", e);
            }
        }
    }
}
