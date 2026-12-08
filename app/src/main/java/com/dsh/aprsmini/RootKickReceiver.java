package com.dsh.aprsmini;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Entry point for the root-side watchdog script. It is exported so a root
 * shell can reach it, and guarded by a per-install random token that lives in
 * the app's private preferences: without the token the broadcast is ignored, so
 * a third-party app cannot keep this app awake.
 */
public class RootKickReceiver extends BroadcastReceiver {

    private static final String TAG = "AprsMiniRoot";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !RootHelper.ACTION_KICK.equals(intent.getAction())) {
            return;
        }
        SharedPreferences p = Prefs.sp(context);
        if (Prefs.servicesSuspended(p)) {
            // User swiped the app away; the root daemon must respect that.
            return;
        }
        String expected = Prefs.get(p, Prefs.ROOT_TOKEN, "");
        String got = intent.getStringExtra("token");
        if (expected == null || expected.length() < 16 || !expected.equals(got)) {
            Log.w(TAG, "kick without a valid token ignored");
            return;
        }
        KeepAlive.sync(context);
        KeepAlive.startNeeded(context);
    }
}
