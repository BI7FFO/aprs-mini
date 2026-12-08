package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;

/**
 * Root capability probe and root-side keep-alive.
 *
 * <p>Why the app asks for root: Android's and the vendor's own power managers
 * still kill the foreground services on some ROMs. Root lets the app do three
 * things an ordinary app cannot do for itself:</p>
 *
 * <ul>
 *   <li>force the package onto the system power whitelist and set its standby
 *       bucket to {@code active};</li>
 *   <li>grant the background-run app-op without a user round-trip in Settings;</li>
 *   <li>install an external watchdog shell loop that re-broadcasts a kick to the
 *       app whenever its process disappears. The broadcast is guarded by a
 *       per-install random token stored in the app's private preferences, so no
 *       other app can use it to keep this app awake.</li>
 * </ul>
 *
 * <p>Result mapping for {@link #check()}:
 * <ul>
 *   <li>{@link State#GRANTED} - {@code su} ran and reported {@code uid=0};</li>
 *   <li>{@link State#DENIED} - {@code su} exists but the request failed (the
 *       user pressed Deny in Magisk, or the grant was revoked);</li>
 *   <li>{@link State#NO_ROOT} - no {@code su} binary, or no answer within the
 *       timeout (unrooted phone, or the prompt was never answered).</li>
 * </ul>
 */
final class RootHelper {

    private static final String TAG = "AprsMiniRoot";

    /** Broadcast handled by {@link RootKickReceiver}. */
    static final String ACTION_KICK = "com.dsh.aprsmini.ROOT_KICK";

    /** Watchdog script the root shell keeps running. */
    private static final String WATCHDOG = "/data/local/tmp/aprs-mini-watchdog.sh";

    /** Do not re-run the whole root batch more often than this. */
    private static final long APPLY_INTERVAL_MS = 60 * 60 * 1000L;

    /** How long to wait for Magisk to answer before treating it as "no root". */
    private static final long TIMEOUT_MS = 9000L;

    enum State {
        UNKNOWN,
        GRANTED,
        DENIED,
        NO_ROOT
    }

    private RootHelper() {
    }

    /** Runs {@code su -c id} with a timeout and classifies the outcome. */
    static State check() {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
        } catch (IOException e) {
            // No su binary on PATH: the phone is simply not rooted.
            return State.NO_ROOT;
        }
        try {
            if (!process.waitFor(TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                process.destroy();
                // No feedback (no prompt shown, or the user is still deciding).
                return State.NO_ROOT;
            }
            int code = process.exitValue();
            String output = readAll(process);
            if (code == 0 && output.contains("uid=0")) {
                return State.GRANTED;
            }
            if (code == 0) {
                // su answered but without root: treat as missing capability.
                return State.NO_ROOT;
            }
            return State.DENIED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return State.NO_ROOT;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    /** Runs a shell snippet as root; returns true on exit code 0. */
    static boolean runAsRoot(String script) {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"su", "-c", script});
        } catch (IOException e) {
            Log.w(TAG, "su missing", e);
            return false;
        }
        try {
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroy();
                return false;
            }
            readAll(process);
            return process.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    /**
     * Applies the root keep-alive: power whitelist, background app-op, active
     * standby bucket, and the external watchdog. Throttled so service starts do
     * not fork a root shell every minute.
     */
    static boolean applyKeepAlive(Context context, boolean force) {
        SharedPreferences p = Prefs.sp(context);
        if (!Prefs.getBool(p, Prefs.ROOT_GRANTED, false)) {
            return false;
        }
        long now = System.currentTimeMillis();
        long last = p.getLong(Prefs.ROOT_LAST_APPLY, 0L);
        if (!force && now - last < APPLY_INTERVAL_MS) {
            return true;
        }
        String pkg = context.getPackageName();
        String script = ""
                + "cmd deviceidle whitelist +" + pkg + " >/dev/null 2>&1;"
                + "dumpsys deviceidle whitelist +" + pkg + " >/dev/null 2>&1;"
                + "cmd appops set " + pkg + " RUN_IN_BACKGROUND allow >/dev/null 2>&1;"
                + "cmd appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1;"
                + "am set-standby-bucket " + pkg + " active >/dev/null 2>&1;"
                + "cmd activity set-inactive " + pkg + " false >/dev/null 2>&1;"
                + "true";
        boolean ok = runAsRoot(script);
        if (ok) {
            p.edit().putLong(Prefs.ROOT_LAST_APPLY, now).apply();
        }
        return ok;
    }

    /**
     * Writes the watchdog script into the app cache (the app can write there,
     * root can read it) and re-installs the running copy under /data/local/tmp.
     */
    static boolean installWatchdog(Context context) {
        SharedPreferences p = Prefs.sp(context);
        if (!Prefs.getBool(p, Prefs.ROOT_GRANTED, false)) {
            return false;
        }
        File cache = new File(context.getCacheDir(), "aprs-mini-watchdog.sh");
        try (OutputStreamWriter w = new OutputStreamWriter(
                new FileOutputStream(cache), StandardCharsets.UTF_8)) {
            w.write(watchdogScript(context.getPackageName(), token(p)));
        } catch (IOException e) {
            Log.w(TAG, "watchdog script write failed", e);
            return false;
        }
        // Serialize re-installs with an atomic mkdir lock: several app starts can
        // race here, and a duplicated watchdog means duplicated wakeups. The
        // pattern is anchored because Android's /proc cmdline uses the full
        // argv[0] ("/system/bin/sh"), and a loose match would also hit this very
        // install command.
        String pattern = "^/system/bin/sh " + WATCHDOG + "$";
        String install = ""
                + "L=/data/local/tmp/aprs-mini-watchdog.lock;"
                + "i=0;"
                + "while ! mkdir \"$L\" 2>/dev/null; do"
                + " i=$((i+1));"
                + " if [ $i -ge 100 ]; then rm -rf \"$L\"; fi;"
                + " sleep 0.1;"
                + "done;"
                // Already running the exact same script: nothing to restart. This
                // makes every later app start a no-op instead of a restart storm.
                + "if pgrep -f '" + pattern + "' >/dev/null 2>&1"
                + " && cmp -s '" + cache.getAbsolutePath() + "' " + WATCHDOG + "; then"
                + " rmdir \"$L\"; exit 0;"
                + "fi;"
                + "pkill -f '" + pattern + "' >/dev/null 2>&1;"
                + "cp '" + cache.getAbsolutePath() + "' " + WATCHDOG + ";"
                + "chmod 700 " + WATCHDOG + ";"
                + "setsid /system/bin/sh " + WATCHDOG + " >/dev/null 2>&1 </dev/null"
                + " || nohup /system/bin/sh " + WATCHDOG + " >/dev/null 2>&1 </dev/null &"
                + "sleep 1;"
                + "pgrep -f '" + pattern + "' >/dev/null 2>&1;"
                + "rc=$?;"
                + "rmdir \"$L\";"
                + "exit $rc";
        return runAsRoot(install);
    }

    /** Stops and removes the root watchdog (used when root is revoked). */
    static void stopWatchdog() {
        runAsRoot("pkill -f '^/system/bin/sh " + WATCHDOG + "$' >/dev/null 2>&1;"
                + " rm -f " + WATCHDOG + "; true");
    }

    private static String watchdogScript(String pkg, String token) {
        return "#!/system/bin/sh\n"
                + "# APRS Mini root watchdog, installed by the app.\n"
                // Single instance: toybox flock cannot use an inherited fd under
                // mksh, so compare PIDs instead. A racing second copy sees the
                // first one and exits before doing any work.
                + "me=$$\n"
                + "for p in $(pgrep -f '^/system/bin/sh " + WATCHDOG + "$'); do\n"
                + "  [ \"$p\" = \"$me\" ] || exit 0\n"
                + "done\n"
                + "PKG=" + pkg + "\n"
                + "PREFS=/data/data/" + pkg + "/shared_prefs/" + Prefs.FILE + ".xml\n"
                + "TOKEN=" + token + "\n"
                + "while true; do\n"
                + "  sleep 90\n"
                + "  if pidof \"$PKG\" >/dev/null 2>&1; then continue; fi\n"
                + "  if grep -q 'name=\"services_suspended\" value=\"true\"'"
                + " \"$PREFS\" 2>/dev/null; then continue; fi\n"
                + "  if ! grep -qE 'name=\"(timer_enabled|audio_parse|igate_enabled)\""
                + " value=\"true\"' \"$PREFS\" 2>/dev/null; then continue; fi\n"
                // Swiping the task away on some ROMs ends in a force-stop, which
                // normally swallows broadcasts. ask the system to include the
                // stopped package; fall back to a plain broadcast on old am.
                + "  am broadcast --include-stopped-packages -a " + ACTION_KICK
                + " -n \"$PKG/.RootKickReceiver\" --es token \"$TOKEN\" >/dev/null 2>&1"
                + " || am broadcast -a " + ACTION_KICK
                + " -n \"$PKG/.RootKickReceiver\" --es token \"$TOKEN\" >/dev/null 2>&1\n"
                + "done\n";
    }

    /** Starts a system screen as root; OEM activities are often unexported. */
    static void startActivityAsRoot(String flattenedComponent) {
        runAsRoot("am start -n '" + flattenedComponent + "' >/dev/null 2>&1");
    }

    /** Per-install random kick token; generated once and kept in prefs. */
    static String token(SharedPreferences p) {
        String token = Prefs.get(p, Prefs.ROOT_TOKEN, "");
        if (token == null || token.length() < 16) {
            byte[] raw = new byte[12];
            new SecureRandom().nextBytes(raw);
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            token = sb.toString();
            Prefs.put(p, Prefs.ROOT_TOKEN, token);
        }
        return token;
    }

    private static String readAll(Process process) {
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                out.append(line).append('\n');
            }
        } catch (IOException ignored) {
        }
        return out.toString();
    }
}
