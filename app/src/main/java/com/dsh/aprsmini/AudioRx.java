package com.dsh.aprsmini;

import android.content.Context;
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
    private static final int WINDOW_SAMPLES = SR * 18 / 10;
    private static final long DECODE_EVERY_SAMPLES = SR * 7 / 10;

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

        short[] chunk = new short[1024];
        short[] ring = new short[SR * 3];
        int writePos = 0;
        long totalSamples = 0;
        long sinceDecode = 0;
        long lastLevelAt = 0;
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
                ring[writePos] = s;
                writePos++;
                if (writePos == ring.length) {
                    writePos = 0;
                }
            }
            totalSamples += read;
            sinceDecode += read;
            long now = System.currentTimeMillis();
            if (now - lastLevelAt >= 50L) {
                lastLevelAt = now;
                double rms = Math.sqrt(sum / (double) read);
                double dbfs = rms <= 1.0 ? -90.0
                        : 20.0 * Math.log10(rms / 32768.0);
                float level = (float) Math.max(0.0, Math.min(1.0,
                        (dbfs + 65.1) / 49.8));
                main.post(() -> listener.onLevel(level));
            }
            if (totalSamples >= WINDOW_SAMPLES && sinceDecode >= DECODE_EVERY_SAMPLES) {
                sinceDecode = 0;
                int count = (int) Math.min(totalSamples, WINDOW_SAMPLES);
                short[] window = new short[count];
                int start = writePos - count;
                while (start < 0) {
                    start += ring.length;
                }
                for (int i = 0; i < count; i++) {
                    window[i] = ring[(start + i) % ring.length];
                }
                String packet = null;
                try {
                    packet = Afsk1200.demodulate(window, SR);
                } catch (RuntimeException ignored) {
                }
                if (packet != null && !packet.isEmpty()) {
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
