package com.dsh.aprsmini;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private static final Pattern AXIS_MAX = Pattern.compile("max\\s+(-?\\d+)");

    private final Context context;
    private final Listener listener;
    private final int statusBarPx;
    private final int screenWidthPx;
    private final int screenHeightPx;
    private int rawMaxX;
    private int rawMaxY;

    private volatile boolean running;
    private Process process;
    private Thread thread;

    StatusBarTapWatcher(Context context, int statusBarPx,
                        int screenWidthPx, int screenHeightPx,
                        Listener listener) {
        this.context = context.getApplicationContext();
        this.statusBarPx = Math.max(statusBarPx, 40);
        this.screenWidthPx = Math.max(screenWidthPx, 1);
        this.screenHeightPx = Math.max(screenHeightPx, 1);
        this.rawMaxX = this.screenWidthPx;
        this.rawMaxY = this.screenHeightPx;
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

    /**
     * getevent speaks in raw touchscreen axis units, not screen pixels.  On
     * many panels the Y range is 0..4095 even when the screen is 1080px high;
     * comparing those values directly with the status-bar height makes almost
     * any tap look like it started at the top.  Query the axis ranges once and
     * scale them to screen pixels.
     */
    private void loadAxisRanges() {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", "getevent -p")
                    .redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    p.getInputStream(), StandardCharsets.UTF_8))) {
                int blockX = 0;
                int blockY = 0;
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("add device")) {
                        blockX = 0;
                        blockY = 0;
                        continue;
                    }
                    if (line.contains("ABS (0003)")) {
                        continue;
                    }
                    if (line.contains("0035")) {
                        blockX = axisMax(line);
                    } else if (line.contains("0036")) {
                        blockY = axisMax(line);
                    }
                    if (blockX > 0 && blockY > 0) {
                        rawMaxX = blockX;
                        rawMaxY = blockY;
                        return;
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    private static int axisMax(String line) {
        Matcher matcher = AXIS_MAX.matcher(line);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    private void loop() {
        loadAxisRanges();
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
        boolean hasPosition = false;
        long downAt = 0;
        int currentX = 0;
        int currentY = 0;
        int startX = 0;
        int startY = 0;
        String line;
        while (running && (line = reader.readLine()) != null) {
            if (line.contains("ABS_MT_POSITION_X")) {
                currentX = hexValue(line);
                hasPosition = true;
                if (down && !hasStart) {
                    startX = currentX;
                    hasStart = true;
                }
                continue;
            }
            if (line.contains("ABS_MT_POSITION_Y")) {
                currentY = hexValue(line);
                hasPosition = true;
                if (down && !hasStart) {
                    startY = currentY;
                    hasStart = true;
                }
                continue;
            }
            if (line.contains("ABS_MT_TRACKING_ID")) {
                if (line.trim().endsWith("ffffffff")) {
                    if (down) {
                        maybeTap(downAt, startX, startY, currentX, currentY,
                                hasStart && hasPosition);
                    }
                    down = false;
                    hasStart = false;
                    hasPosition = false;
                } else if (!down) {
                    down = true;
                    downAt = System.currentTimeMillis();
                    startX = currentX;
                    startY = currentY;
                    hasStart = hasPosition;
                }
                continue;
            }
            if (line.contains("BTN_TOUCH")) {
                boolean pressed = line.trim().endsWith("00000001");
                if (pressed && !down) {
                    down = true;
                    downAt = System.currentTimeMillis();
                    startX = currentX;
                    startY = currentY;
                    hasStart = hasPosition;
                } else if (!pressed && down) {
                    maybeTap(downAt, startX, startY, currentX, currentY,
                            hasStart && hasPosition);
                    down = false;
                    hasStart = false;
                    hasPosition = false;
                }
            }
        }
        if (down && hasStart && hasPosition) {
            maybeTap(downAt, startX, startY, currentX, currentY, true);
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
        int screenDownX = scaleX(downX);
        int screenDownY = scaleY(downY);
        int screenUpX = scaleX(upX);
        int screenUpY = scaleY(upY);
        if (Math.abs(screenUpX - screenDownX)
                + Math.abs(screenUpY - screenDownY) > TAP_MAX_SLOP_PX) {
            return;
        }
        // Both endpoints must actually be inside the status-bar strip.  The
        // old check treated an uninitialised downY=0 as a status-bar touch.
        if (screenDownY > statusBarPx || screenUpY > statusBarPx) {
            return;
        }
        Listener l = listener;
        if (l != null) {
            l.onStatusBarTap();
        }
    }

    private int scaleX(int raw) {
        if (rawMaxX <= 0) {
            return raw;
        }
        return (int) Math.round((double) raw * screenWidthPx / rawMaxX);
    }

    private int scaleY(int raw) {
        if (rawMaxY <= 0) {
            return raw;
        }
        return (int) Math.round((double) raw * screenHeightPx / rawMaxY);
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
