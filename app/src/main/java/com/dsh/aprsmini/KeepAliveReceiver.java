package com.dsh.aprsmini;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Watchdog / boot receiver: re-arms the alarm and resurrects the foreground
 * services the user had switched on. Runs after process death (alarm) and after
 * a reboot or app upgrade (BOOT_COMPLETED, MY_PACKAGE_REPLACED).
 */
public class KeepAliveReceiver extends BroadcastReceiver {

    private static final String TAG = "AprsMiniKeepAlive";

    @Override
    public void onReceive(Context context, Intent intent) {
        // Re-arm before doing anything that might throw, so one bad start does
        // not cost the next watchdog round.
        KeepAlive.sync(context);

        SharedPreferences p = Prefs.sp(context);
        if (!KeepAlive.needed(context)) {
            return;
        }
        KeepAlive.startNeeded(context);

        // A reboot dropped the root watchdog with the rest of the processes.
        // Re-install it in the background so onReceive still returns quickly.
        if (Prefs.getBool(p, Prefs.ROOT_GRANTED, false)) {
            final PendingResult pending = goAsync();
            final Context app = context.getApplicationContext();
            new Thread(() -> {
                try {
                    RootHelper.applyKeepAlive(app, false);
                    RootHelper.installWatchdog(app);
                } catch (RuntimeException e) {
                    Log.w(TAG, "root watchdog re-install failed", e);
                } finally {
                    pending.finish();
                }
            }, "aprs-root-restore").start();
        }
    }
}
