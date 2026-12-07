package com.dsh.aprsmini;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;


/** Microphone receiver used by the background audio foreground service. */
public final class AudioRx {

    public interface Listener {
        void onLevel(float level);

        void onPacket(String tnc2);

        void onError(String message);
    }

    private static final int SR = Afsk1200.SAMPLE_RATE;
    /** Squelch hang time: keeps decoding after the level dips mid-packet. */
    private static final long HANG_MS = 500L;
    /** 48 kHz 6 dB de-emphasis + band-pass FIR from APRSdroid/javAX25. */
    private static final double[] APRSDROID_48K = {
            -0.005028936, -0.01090705, -0.0168068, -0.02230031,
            -0.02695781, -0.03038067, -0.03223361, -0.03227344,
            -0.03037178, -0.02652998, -0.02088457, -0.01370266,
            -0.005367345, 0.003646094, 0.01280138, 0.02153775,
            0.02930895, 0.03562187, 0.04007171, 0.04237116,
            0.04237116, 0.04007171, 0.03562187, 0.02930895,
            0.02153775, 0.01280138, 0.003646094, -0.005367345,
            -0.01370266, -0.02088457, -0.02652998, -0.03037178,
            -0.03227344, -0.03223361, -0.03038067, -0.02695781,
            -0.02230031, -0.0168068, -0.01090705, -0.005028936
    };

    private static final long THRESHOLD_REFRESH_MS = 250L;

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private Thread thread;
    private AudioRecord recorder;

    public AudioRx(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        thread = new Thread(this::loop, "aprs-audio-rx");
        thread.start();
    }

    public void stop() {
        running = false;
        AudioRecord r = recorder;
        if (r != null) {
            try {
                r.stop();
            } catch (RuntimeException ignored) {
            }
            try {
                r.release();
            } catch (RuntimeException ignored) {
            }
            recorder = null;
        }
        Thread t = thread;
        thread = null;
        if (t != null) {
            t.interrupt();
        }
    }

    private void loop() {
        int min = AudioRecord.getMinBufferSize(SR,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufferSize = Math.max(min, SR / 2);
        AudioRecord record = openRecord(bufferSize);
        if (record == null) {
            fail("麦克风不可用或权限被拒绝");
            return;
        }
        recorder = record;
        try {
            record.startRecording();
        } catch (RuntimeException e) {
            fail("无法开始录音");
            return;
        }

        AfskDemod demod = new AfskDemod(SR);
        // APRSdroid/javAX25 high-quality receiver runs a 6 dB de-emphasis +
        // band-pass filter before correlation.  Keep the raw path as well and
        // accept whichever path decodes; this avoids regressing clean audio.
        AfskDemod filteredDemod = new AfskDemod(SR);
        double[] filterState = new double[APRSDROID_48K.length];
        int filterPos = 0;
        short[] chunk = new short[1024];
        java.util.List<String> packets = new java.util.ArrayList<>();
        double dc = 0;
        long lastLevelAt = 0;
        long lastThresholdAt = 0;
        float threshold = Prefs.squelch(Prefs.sp(context));
        long hangUntil = 0;
        boolean squelchOpen = false;
        String lastPacket = "";
        long lastPacketAt = 0;

        while (running) {
            int read;
            try {
                read = record.read(chunk, 0, chunk.length);
            } catch (RuntimeException e) {
                break;
            }
            if (read <= 0) {
                continue;
            }
            double sum = 0;
            for (int i = 0; i < read; i++) {
                short s = chunk[i];
                sum += (double) s * s;
            }
            long now = System.currentTimeMillis();
            double rms = Math.sqrt(sum / (double) read);
            double dbfs = rms <= 1.0 ? -90.0 : 20.0 * Math.log10(rms / 32768.0);
            float level = (float) Math.max(0.0, Math.min(1.0, (dbfs + 65.1) / 49.8));

            if (now - lastThresholdAt >= THRESHOLD_REFRESH_MS) {
                lastThresholdAt = now;
                threshold = Prefs.squelch(Prefs.sp(context));
            }
            if (level >= threshold) {
                hangUntil = now + HANG_MS;
            }
            boolean active = level >= threshold || now < hangUntil;
            if (!active && squelchOpen) {
                demod.reset();
                filteredDemod.reset();
                java.util.Arrays.fill(filterState, 0);
                filterPos = 0;
            }
            squelchOpen = active;

            if (now - lastLevelAt >= 50L) {
                lastLevelAt = now;
                final float reported = level;
                main.post(() -> listener.onLevel(reported));
            }

            if (active) {
                packets.clear();
                for (int i = 0; i < read; i++) {
                    // One-pole DC blocker: microphones and AGC both can bias the
                    // correlator, which would otherwise skew mark/space powers.
                    dc += (chunk[i] - dc) * 0.0005;
                    double sample = Math.max(Short.MIN_VALUE,
                            Math.min(Short.MAX_VALUE, chunk[i] - dc));
                    String raw = demod.feed(sample);
                    if (raw != null && !raw.isEmpty()) {
                        packets.add(raw);
                    }

                    filterState[filterPos] = sample;
                    double filtered = 0;
                    for (int k = 0; k < APRSDROID_48K.length; k++) {
                        int idx = filterPos - k;
                        if (idx < 0) {
                            idx += APRSDROID_48K.length;
                        }
                        filtered += APRSDROID_48K[k] * filterState[idx];
                    }
                    filterPos++;
                    if (filterPos == APRSDROID_48K.length) {
                        filterPos = 0;
                    }
                    String extra = filteredDemod.feed(filtered);
                    if (extra != null && !extra.isEmpty()) {
                        packets.add(extra);
                    }
                }
                for (int i = 0; i < packets.size(); i++) {
                    String packet = packets.get(i);
                    long t = System.currentTimeMillis();
                    if (!packet.equals(lastPacket) || t - lastPacketAt > 4000L) {
                        lastPacket = packet;
                        lastPacketAt = t;
                        final String p = packet;
                        main.post(() -> listener.onPacket(p));
                    }
                }
            }
        }
        try {
            record.stop();
        } catch (RuntimeException ignored) {
        }
        try {
            record.release();
        } catch (RuntimeException ignored) {
        }
        recorder = null;
    }

    private AudioRecord openRecord(int bufferSize) {
        int[] sources;
        if (Build.VERSION.SDK_INT >= 24) {
            sources = new int[]{
                    MediaRecorder.AudioSource.UNPROCESSED,
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC
            };
        } else {
            sources = new int[]{
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC
            };
        }
        for (int source : sources) {
            AudioRecord record = null;
            try {
                record = new AudioRecord(source, SR,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, bufferSize);
                if (record.getState() == AudioRecord.STATE_INITIALIZED) {
                    return record;
                }
            } catch (RuntimeException ignored) {
            }
            if (record != null) {
                try {
                    record.release();
                } catch (RuntimeException ignored) {
                }
            }
        }
        return null;
    }

    private void fail(String message) {
        running = false;
        main.post(() -> listener.onError(message));
    }
}
