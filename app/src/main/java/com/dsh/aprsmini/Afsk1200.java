package com.dsh.aprsmini;

import java.util.ArrayList;
import java.util.List;

/** Bell 202 AFSK 1200 baud modem used for APRS audio. */
public final class Afsk1200 {

    public static final int SAMPLE_RATE = 44100;
    public static final int MARK_HZ = 1200;
    public static final int SPACE_HZ = 2200;
    public static final double BAUD = 1200.0;

    private Afsk1200() {
    }

    public static short[] modulate(String tnc2, int sampleRate, int preCarrierMs,
                                   int postCarrierMs) {
        byte[] frame = Ax25Codec.encode(tnc2);
        if (frame == null) {
            return null;
        }
        List<Integer> bits = hdlcBits(frame);
        if (bits.isEmpty()) {
            return null;
        }
        List<Integer> tones = new ArrayList<>(bits.size());
        int level = 1;
        for (int bit : bits) {
            if (bit == 0) {
                level ^= 1;
            }
            tones.add(level);
        }
        int pre = Math.max(0, Math.min(900, preCarrierMs)) * sampleRate / 1000;
        int post = Math.max(0, postCarrierMs) * sampleRate / 1000;
        double spb = sampleRate / BAUD;
        int dataSamples = (int) Math.round(bits.size() * spb);
        short[] pcm = new short[pre + dataSamples + post + 1];
        double phase = 0;
        int pos = 0;
        for (int i = 0; i < pre; i++) {
            pcm[pos++] = (short) Math.round(Math.sin(phase) * 0.35 * 32767);
            phase += 2 * Math.PI * MARK_HZ / sampleRate;
            if (phase > Math.PI * 2) {
                phase -= Math.PI * 2;
            }
        }
        int sampleCursor = 0;
        for (int i = 0; i < tones.size(); i++) {
            int freq = tones.get(i) == 1 ? MARK_HZ : SPACE_HZ;
            int next = (int) Math.round((i + 1) * spb);
            int count = next - sampleCursor;
            double step = 2 * Math.PI * freq / sampleRate;
            for (int j = 0; j < count; j++) {
                pcm[pos++] = (short) Math.round(Math.sin(phase) * 0.35 * 32767);
                phase += step;
                if (phase > Math.PI * 2) {
                    phase -= Math.PI * 2;
                }
            }
            sampleCursor = next;
        }
        while (pos < pcm.length) {
            pcm[pos++] = (short) Math.round(Math.sin(phase) * 0.35 * 32767);
            phase += 2 * Math.PI * MARK_HZ / sampleRate;
            if (phase > Math.PI * 2) {
                phase -= Math.PI * 2;
            }
        }
        return pcm;
    }

    public static String demodulate(short[] samples, int sampleRate) {
        if (samples == null || samples.length < 500) {
            return null;
        }
        double spb = sampleRate / BAUD;
        int phases = (int) Math.ceil(spb);
        int[][] tonePairs = {
                {1200, 2200},
                {1150, 2150},
                {1250, 2250}
        };
        double[] fractions = {1.0, 0.75};
        for (int[] pair : tonePairs) {
            for (double fraction : fractions) {
                for (int phase = 0; phase < phases; phase++) {
                    String decoded = decodePhase(samples, sampleRate, phase, spb,
                            pair[0], pair[1], fraction);
                    if (decoded != null) {
                        return decoded;
                    }
                }
            }
        }
        return null;
    }

    private static String decodePhase(short[] samples, int sampleRate,
                                      int phase, double spb,
                                      double markHz, double spaceHz,
                                      double fraction) {
        int bitCount = (int) ((samples.length - phase) / spb);
        if (bitCount < 64) {
            return null;
        }
        int window = (int) Math.max(8, Math.round(spb * fraction));
        int previousTone = -1;
        List<Integer> bits = new ArrayList<>(bitCount);
        for (int i = 0; i < bitCount; i++) {
            int start = (int) Math.round(phase + i * spb + (spb - window) / 2.0);
            if (start < 0 || start + window > samples.length) {
                break;
            }
            double mark = power(samples, start, window, markHz, sampleRate);
            double space = power(samples, start, window, spaceHz, sampleRate);
            int tone = mark >= space ? 1 : 0;
            if (previousTone < 0) {
                previousTone = tone;
                bits.add(1);
            } else {
                bits.add(tone == previousTone ? 1 : 0);
                previousTone = tone;
            }
        }
        return Hdlc.decode(bits);
    }

    private static double power(short[] samples, int start, int len,
                                double freq, int sampleRate) {
        double w = 2 * Math.PI * freq / sampleRate;
        double coeff = 2 * Math.cos(w);
        double s0 = 0;
        double s1 = 0;
        double s2 = 0;
        for (int i = 0; i < len; i++) {
            s0 = samples[start + i] + coeff * s1 - s2;
            s2 = s1;
            s1 = s0;
        }
        return s1 * s1 + s2 * s2 - coeff * s1 * s2;
    }

    private static List<Integer> hdlcBits(byte[] frame) {
        List<Integer> bits = new ArrayList<>();
        addFlag(bits);
        int ones = 0;
        for (byte b : frame) {
            for (int bit = 0; bit < 8; bit++) {
                int value = (b >> bit) & 1;
                bits.add(value);
                if (value == 1) {
                    ones++;
                    if (ones == 5) {
                        bits.add(0);
                        ones = 0;
                    }
                } else {
                    ones = 0;
                }
            }
        }
        addFlag(bits);
        return bits;
    }

    private static void addFlag(List<Integer> bits) {
        int flag = 0x7E;
        for (int i = 0; i < 8; i++) {
            bits.add((flag >> i) & 1);
        }
    }

    private static final class Hdlc {
        static String decode(List<Integer> bits) {
            List<Integer> flags = new ArrayList<>();
            int shift = 0;
            for (int i = 0; i < bits.size(); i++) {
                shift = ((shift >>> 1) | (bits.get(i) << 7)) & 0xFF;
                if (shift == 0x7E) {
                    flags.add(i);
                }
            }
            for (int f = 0; f + 1 < flags.size(); f++) {
                int start = flags.get(f) + 1;
                int end = flags.get(f + 1) - 7;
                if (end - start < 64) {
                    continue;
                }
                byte[] frame = extract(start, end, bits);
                if (frame == null) {
                    continue;
                }
                String result = Ax25Codec.decode(frame);
                if (result != null) {
                    return result;
                }
            }
            return null;
        }

        private static byte[] extract(int start, int end, List<Integer> bits) {
            List<Byte> out = new ArrayList<>();
            int current = 0;
            int count = 0;
            int ones = 0;
            for (int i = start; i < end; i++) {
                int bit = bits.get(i);
                if (bit == 1) {
                    ones++;
                    if (ones >= 6) {
                        return null;
                    }
                } else {
                    if (ones == 5) {
                        ones = 0;
                        continue;
                    }
                    ones = 0;
                }
                current |= bit << count;
                count++;
                if (count == 8) {
                    out.add((byte) current);
                    current = 0;
                    count = 0;
                }
            }
            if (count != 0 || out.size() < 17) {
                return null;
            }
            byte[] frame = new byte[out.size()];
            for (int i = 0; i < out.size(); i++) {
                frame[i] = out.get(i);
            }
            return frame;
        }
    }
}
