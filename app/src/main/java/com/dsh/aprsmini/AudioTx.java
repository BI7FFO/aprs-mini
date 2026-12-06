package com.dsh.aprsmini;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

/** Plays a generated APRS AFSK burst. No microphone permission is required. */
public final class AudioTx {

    private AudioTx() {
    }

    public static void play(Context context, String tnc2, int preCarrierMs) throws Exception {
        int clamped = Math.max(0, Math.min(900, preCarrierMs));
        StringBuilder errors = new StringBuilder();
        int[] rates = {44100, 48000, 22050};
        for (int rate : rates) {
            try {
                playAtRate(tnc2, rate, clamped);
                return;
            } catch (Exception e) {
                Log.e("APRS-AudioTx", "rate " + rate + " failed", e);
                if (errors.length() > 0) {
                    errors.append("；");
                }
                errors.append(rate).append("Hz:").append(
                        e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }
        throw new IllegalStateException("音频输出初始化失败（" + errors + "）");
    }

    private static void playAtRate(String tnc2, int rate, int preCarrierMs)
            throws Exception {
        short[] pcm = Afsk1200.modulate(tnc2, rate, preCarrierMs, 60);
        if (pcm == null || pcm.length == 0) {
            throw new IllegalArgumentException("音频报文生成失败");
        }
        int min = AudioTrack.getMinBufferSize(rate,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) {
            throw new IllegalStateException("采样率不支持（min=" + min + "）");
        }
        int bufferSize = Math.max(min, Math.min(pcm.length * 2, rate / 2 * 2));
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build();
        AudioTrack track;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
        } catch (Throwable t) {
            throw new IllegalStateException("Builder失败：" + t, t);
        }
        try {
            if (track.getState() != AudioTrack.STATE_INITIALIZED) {
                throw new IllegalStateException("未初始化 state=" + track.getState()
                        + " min=" + min + " buf=" + bufferSize);
            }
            track.play();
            int offset = 0;
            while (offset < pcm.length) {
                int written = track.write(pcm, offset, pcm.length - offset);
                if (written <= 0) {
                    throw new IllegalStateException("音频写入失败（" + written + "）");
                }
                offset += written;
            }
            long duration = (long) pcm.length * 1000L / rate;
            Thread.sleep(duration + 300L);
            track.stop();
        } finally {
            try {
                track.release();
            } catch (RuntimeException ignored) {
            }
        }
    }
}
