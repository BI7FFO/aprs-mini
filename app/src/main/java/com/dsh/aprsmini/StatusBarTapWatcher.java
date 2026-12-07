package com.dsh.aprsmini;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Watches the status bar for taps through a root shell.
 *
 * <p>Android gives apps no touch events in the status bar: that strip belongs to
 * SystemUI, which is why the iOS "tap the status bar to scroll to top" gesture
 * has no built-in equivalent. With root we can observe the touchscreen device
 * itself: {@code getevent -lt} runs as root and streams raw input events, and
 * this class turns "short tap in the top strip" into a callback.
 *
 * <p>The watcher only runs while the activity is in the foreground, so it costs
 * nothing in the background, and it never consumes or injects events - it only
 * reads them.
 */
final class StatusBarTapWatcher {

    interface Listener {
        void onStatusBarTap();
    }

    private static final String TAG = "AprsMiniStatusBar";
    /** A tap must be shorter than this and barely move. */
    private static final long TAP_MAX_MS = 400L;
    private static final int TAP_MAX_SLOP_PX = 48;

    private final Context context;
    private final Listener listener;
    private final int statusBarPx;

    private volatile boolean running;
    private Process process;
    private Thread thread;

    StatusBarTapWatcher(Context context, int statusBarPx, Listener listener) {
        this.context = context.getApplicationContext();
        this.statusBarPx = Math.max(statusBarPx, 40);
        this.listener = listener;
    }

    void start() {
        if (running) {
            return;
        }
        running = true;
        killStaleReaders();
        thread = new Thread(this::loop, "aprs-statusbar");
        thread.setDaemon(true);
        thread.start();
    }

    void stop() {
        running = false;
        Process p = process;
        process = null;
        if (p != null) {
            try {
                p.destroy();
            } catch (RuntimeException ignored) {
            }
        }
        Thread t = thread;
        thread = null;
        if (t != null) {
            t.interrupt();
        }
    }

    /** A killed app leaves its root reader behind; sweep it before starting. */
    private void killStaleReaders() {
        try {
            new ProcessBuilder("su", "-c", "pkill -f 'getevent -lt'")
                    .redirectErrorStream(true)
                    .start()
                    .waitFor();
        } catch (Exception ignored) {
        }
    }

    private void loop() {
        while (running) {
            BufferedReader reader = null;
            try {
                Process p = new ProcessBuilder("su", "-c", "getevent -lt")
                        .redirectErrorStream(true)
                        .start();
                process = p;
                reader = new BufferedReader(new InputStreamReader(
                        p.getInputStream(), StandardCharsets.UTF_8));
                parse(reader);
            } catch (IOException e) {
                Log.w(TAG, "getevent unavailable", e);
                // No root or no getevent: do not spin.
                sleep(5000L);
            } finally {
                if (reader != null) {
                    try {
                        reader.close();
                    } catch (IOException ignored) {
                    }
                }
                Process p = process;
                process = null;
                if (p != null) {
                    try {
                        p.destroy();
                    } catch (RuntimeException ignored) {
                    }
                }
            }
            if (running) {
                sleep(2000L);
            }
        }
    }

    private void parse(BufferedReader reader) throws IOException {
        boolean down = false;
        boolean hasStart = false;
        boolean seenX = false;
        boolean seenY = false;
        long downAt = 0;
        int lastX = 0;
        int lastY = 0;
        int downX = 0;
        int downY = 0;
        String line;
        while (running && (line = reader.readLine()) != null) {
            if (line.contains("ABS_MT_TRACKING_ID")) {
                if (line.trim().endsWith("ffffffff")) {
                    if (down) {
                        maybeTap(downAt, downX, downY, lastX, lastY,
                                hasStart && seenX && seenY);
                    }
                    down = false;
                    hasStart = false;
                    seenX = false;
                    seenY = false;
                } else if (!down) {
                    down = true;
                    downAt = System.currentTimeMillis();
                    downX = lastX;
                    downY = lastY;
                    hasStart = seenX && seenY;
                }
                continue;
            }
            if (line.contains("BTN_TOUCH")) {
                boolean pressed = line.trim().endsWith("00000001");
                if (pressed && !down) {
                    down = true;
                    downAt = System.currentTimeMillis();
                    downX = lastX;
                    downY = lastY;
                    hasStart = seenX && seenY;
                } else if (!pressed && down) {
                    maybeTap(downAt, downX, downY, lastX, lastY,
                            hasStart && seenX && seenY);
                    down = false;
                    hasStart = false;
                    seenX = false;
                    seenY = false;
                }
                continue;
            }
            if (line.contains("ABS_MT_POSITION_X")) {
                lastX = hexValue(line);
                seenX = true;
                if (down && !hasStart && seenY) {
                    downX = lastX;
                    downY = lastY;
                    hasStart = true;
                }
            } else if (line.contains("ABS_MT_POSITION_Y")) {
                lastY = hexValue(line);
                seenY = true;
                if (down && !hasStart && seenX) {
                    downX = lastX;
                    downY = lastY;
                    hasStart = true;
                }
            }
        }
        if (down) {
            maybeTap(downAt, downX, downY, lastX, lastY,
                    hasStart && seenX && seenY);
        }
    }

    private void maybeTap(long downAt, int downX, int downY, int upX, int upY,
                          boolean validStart) {
        if (!validStart) {
            return;
        }
        long duration = System.currentTimeMillis() - downAt;
        if (duration > TAP_MAX_MS) {
            return;
        }
        if (Math.abs(upX - downX) + Math.abs(upY - downY) > TAP_MAX_SLOP_PX) {
            return;
        }
        // Both endpoints must really be in the status-bar strip.  Previously
        // an uninitialised downY=0 made every tap look like a status-bar tap.
        if (downY > statusBarPx || upY > statusBarPx) {
            return;
        }
        Listener l = listener;
        if (l != null) {
            l.onStatusBarTap();
        }
    }

    private static int hexValue(String line) {
        int space = line.lastIndexOf(' ');
        if (space < 0 || space + 1 >= line.length()) {
            return 0;
        }
        try {
            return (int) Long.parseLong(line.substring(space + 1).trim(), 16);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
