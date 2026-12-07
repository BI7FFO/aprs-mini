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
    private final int screenHeightPx;
    private volatile int rawStatusBarPx;

    private volatile boolean running;
    private Process process;
    private Thread thread;

    StatusBarTapWatcher(Context context, int statusBarPx, int screenHeightPx,
                        Listener listener) {
        this.context = context.getApplicationContext();
        this.statusBarPx = Math.max(statusBarPx, 40);
        this.screenHeightPx = Math.max(screenHeightPx, 1);
        this.rawStatusBarPx = this.statusBarPx;
        this.listener = listener;
    }

    void start() {
        if (running) {
            return;
        }
        running = true;
        rawStatusBarPx = statusBarPx;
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

    /** Reads the touchscreen ABS_MT_POSITION_Y range and scales the top strip. */
    private int resolveRawStatusBarPx() {
        int maxY = 0;
        BufferedReader reader = null;
        try {
            Process p = new ProcessBuilder("su", "-c", "getevent -p")
                    .redirectErrorStream(true)
                    .start();
            reader = new BufferedReader(new InputStreamReader(
                    p.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                // getevent -p may print ABS codes (0036 = ABS_MT_POSITION_Y)
                // instead of names, depending on the Android build.
                if (!trimmed.startsWith("0036")
                        && !line.contains("ABS_MT_POSITION_Y")
                        && !line.contains("ABS_Y")) {
                    continue;
                }
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("max\\s+(\\d+)")
                        .matcher(line);
                if (m.find()) {
                    try {
                        maxY = Math.max(maxY, Integer.parseInt(m.group(1)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                }
            }
        }
        if (maxY <= 0) {
            return statusBarPx;
        }
        long scaled = (long) statusBarPx * maxY / screenHeightPx;
        return (int) Math.max(1L, Math.min(maxY, scaled));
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
                rawStatusBarPx = resolveRawStatusBarPx();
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
                        down = false;
                        maybeTap(downAt, downX, downY, lastX, lastY);
                    }
                } else if (!down) {
                    down = true;
                    downAt = System.currentTimeMillis();
                    downX = lastX;
                    downY = lastY;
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
                } else if (!pressed && down) {
                    down = false;
                    maybeTap(downAt, downX, downY, lastX, lastY);
                }
                continue;
            }
            if (line.contains("ABS_MT_POSITION_X")) {
                lastX = hexValue(line);
            } else if (line.contains("ABS_MT_POSITION_Y")) {
                lastY = hexValue(line);
            }
        }
        if (down) {
            maybeTap(downAt, downX, downY, lastX, lastY);
        }
    }

    private void maybeTap(long downAt, int downX, int downY, int upX, int upY) {
        long duration = System.currentTimeMillis() - downAt;
        if (duration > TAP_MAX_MS) {
            return;
        }
        // Position events can arrive after the touch-down event.  For a tap,
        // the release point is a safe approximation of the missing start.
        if (downY <= 0 && upY > 0) {
            downY = upY;
        }
        if (downX <= 0 && upX > 0) {
            downX = upX;
        }
        if (downY <= 0 || upY <= 0) {
            return;
        }
        if (Math.abs(upX - downX) + Math.abs(upY - downY) > TAP_MAX_SLOP_PX) {
            return;
        }
        // Both endpoints must be inside the status-bar strip.  Using OR here
        // is essential: a tap that starts at the top but ends in content, or
        // starts at y=0 and ends at the bottom, is not a status-bar tap.
        int limit = rawStatusBarPx;
        if (downY > limit || upY > limit) {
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
