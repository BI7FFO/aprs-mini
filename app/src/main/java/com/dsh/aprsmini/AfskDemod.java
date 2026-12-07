package com.dsh.aprsmini;

/**
 * Streaming Bell 202 AFSK 1200 demodulator for AX.25 UI frames.
 *
 * <p>Per sample, a one-bit sliding Goertzel window at 1200 Hz and at 2200 Hz
 * yields two tone powers; their normalised difference is the soft decision
 * value {@code d} in [-1, 1]. The sign of {@code d} is the current tone, so a
 * sign change of {@code d} is a tone change, and in NRZI a tone change is a bit
 * boundary carrying a zero bit.
 *
 * <p>Decoding therefore needs no bit clock at all: every observed boundary is
 * timestamped (zero crossing interpolated between the two straddling samples),
 * and the number of bit periods until the next boundary says how many "no
 * change" bits came in between. Those are emitted as ones, then the boundary
 * itself as a zero. Each interval is measured independently, so timing error
 * cannot accumulate across a frame - the classic transition-synchronised
 * receiver.
 *
 * <p>This replaces rescanning a long window for every phase/tone combination:
 * state is carried forward sample by sample, one pass decodes every frame in
 * the stream instead of only the first, and only bit boundaries cost any work.
 *
 * <p>Kept free of Android imports so it can be exercised on a desktop JVM.
 */
public final class AfskDemod {

    /** |d| must reach this on the far side of zero before a crossing counts. */
    private static final double CONFIRM_LEVEL = 0.15;
    /** Longest sequence of ones HDLC can produce without a boundary (flag run). */
    private static final int MAX_INTERVAL_BITS = 8;
    /** Longest acceptable AX.25 frame in bytes (256 info + headers, with slack). */
    private static final int MAX_FRAME_BYTES = 512;

    private final double samplesPerBit;
    private final int window;
    private final int halfWindow;
    private final double coeffMark;
    private final double coeffSpace;
    private final double[] ring;
    private final double[] diffDelay;
    private int ringHead;
    private int ringFill;
    private int delayHead;
    private int delayFill;

    private double prevDecision;
    private long sampleIndex;

    private boolean crossingPending;
    private double pendingCrossTime;
    private double lastBoundaryTime = Double.NaN;

    private final BitAccumulator bits = new BitAccumulator(MAX_FRAME_BYTES * 8 + 64);
    private int ones;
    private int rawReg;
    private int rawBits;


    public AfskDemod(int sampleRate) {
        this.samplesPerBit = sampleRate / Afsk1200.BAUD;
        this.window = Math.max(4, (int) Math.round(samplesPerBit));
        // The correlator window ends at the newest sample, so its centre - the
        // instant a decision describes - lags by half a window. Delay the
        // decision stream by that much so crossing times stay honest.
        this.halfWindow = Math.max(1, window / 2);
        this.coeffMark = 2.0 * Math.cos(2.0 * Math.PI * Afsk1200.MARK_HZ / sampleRate);
        this.coeffSpace = 2.0 * Math.cos(2.0 * Math.PI * Afsk1200.SPACE_HZ / sampleRate);
        this.ring = new double[window];
        this.diffDelay = new double[halfWindow];
    }

    /** Drops all state; call when the squelch closes or the source restarts. */
    public void reset() {
        ringHead = 0;
        ringFill = 0;
        delayHead = 0;
        delayFill = 0;
        prevDecision = 0;
        sampleIndex = 0;
        crossingPending = false;
        pendingCrossTime = 0;
        lastBoundaryTime = Double.NaN;
        bits.clear();
        ones = 0;
        rawReg = 0;
        rawBits = 0;
    }

    /**
     * Feeds one PCM sample.
     *
     * @return the decoded TNC2 packet when this sample completes a valid frame,
     *         otherwise {@code null}
     */
    public String feed(short sample) {
        return feed((double) sample);
    }

    /** Feeds one already-filtered (double) sample. */
    public String feed(double sample) {
        ring[ringHead] = sample;
        ringHead = (ringHead + 1) % window;
        if (ringFill < window) {
            ringFill++;
        }

        double diff = 0;
        if (ringFill == window) {
            double mark = power(coeffMark);
            double space = power(coeffSpace);
            double total = mark + space;
            diff = total <= 1e-9 ? 0 : (mark - space) / total;
        }

        if (delayFill < halfWindow) {
            diffDelay[delayFill++] = diff;
            return null;
        }
        double decision = diffDelay[delayHead];
        diffDelay[delayHead] = diff;
        delayHead = (delayHead + 1) % halfWindow;
        sampleIndex++;

        if (crossingPending) {
            // Confirm the crossing once the tone has really swung the other way.
            if (Math.abs(decision) >= CONFIRM_LEVEL) {
                crossingPending = false;
                String packet = onBoundary(pendingCrossTime);
                prevDecision = decision;
                if (packet != null) {
                    return packet;
                }
                return null;
            }
            prevDecision = decision;
            return null;
        }

        if (prevDecision != 0 && (prevDecision > 0) != (decision > 0)
                && decision != 0) {
            // Interpolate the zero crossing between the two straddling samples.
            double fraction = Math.abs(prevDecision)
                    / (Math.abs(prevDecision) + Math.abs(decision));
            crossingPending = true;
            pendingCrossTime = (sampleIndex - 1) + fraction;
        }
        prevDecision = decision;
        return null;
    }

    /** Emits the bits of one transition interval and starts a new one. */
    private String onBoundary(double time) {
        if (Double.isNaN(lastBoundaryTime)) {
            lastBoundaryTime = time;
            return acceptBit(0);
        }
        double delta = time - lastBoundaryTime;
        int periods = (int) Math.round(delta / samplesPerBit);
        if (periods < 1) {
            periods = 1;
        } else if (periods > MAX_INTERVAL_BITS) {
            periods = MAX_INTERVAL_BITS;
        }
        lastBoundaryTime = time;
        String packet = null;
        for (int i = 1; i < periods; i++) {
            String p = acceptBit(1);
            if (p != null) {
                packet = p;
            }
        }
        String last = acceptBit(0);
        return last != null ? last : packet;
    }

    private double power(double coeff) {
        double s1 = 0;
        double s2 = 0;
        int idx = ringHead;   // oldest sample (ring is full)
        for (int i = 0; i < window; i++) {
            double s0 = ring[idx] + coeff * s1 - s2;
            s2 = s1;
            s1 = s0;
            if (++idx == window) {
                idx = 0;
            }
        }
        return s1 * s1 + s2 * s2 - coeff * s1 * s2;
    }

    /** HDLC deframer: flag detect, bit de-stuffing, CRC check. */
    private String acceptBit(int bit) {
        rawReg = ((rawReg >>> 1) | (bit << 7)) & 0xFF;
        if (rawBits < 8) {
            rawBits++;
        }

        if (rawBits >= 8 && rawReg == 0x7E) {
            // Closing/opening flag: the seven flag bits before this zero were
            // already appended as data, so drop exactly those.
            String packet = finishFrame();
            bits.clear();
            ones = 0;
            return packet;
        }

        if (bit == 1) {
            ones++;
            if (ones >= 7) {          // abort
                bits.clear();
                ones = 0;
                return null;
            }
        } else {
            if (ones == 5) {          // stuffed zero, not data
                ones = 0;
                return null;
            }
            ones = 0;
        }

        bits.add(bit);
        return null;
    }

    private String finishFrame() {
        int count = bits.size() - 7;
        if (count < 17 * 8) {
            return null;
        }
        int bytes = count / 8;
        if (bytes > MAX_FRAME_BYTES) {
            return null;
        }
        byte[] frame = new byte[bytes];
        for (int i = 0; i < bytes; i++) {
            int value = 0;
            for (int b = 0; b < 8; b++) {
                value |= bits.get(i * 8 + b) << b;
            }
            frame[i] = (byte) value;
        }
        if (Ax25Codec.crc16(frame, frame.length) != 0xF0B8) {
            return null;
        }
        return Ax25Codec.decode(frame);
    }

    /** Bit buffer: bits are appended in arrival order, LSB-first per byte. */
    private static final class BitAccumulator {
        private final int[] data;
        private int size;

        BitAccumulator(int capacity) {
            data = new int[capacity];
        }

        void add(int bit) {
            if (size < data.length) {
                data[size++] = bit;
            }
        }

        int get(int index) {
            return data[index];
        }

        int size() {
            return size;
        }

        void clear() {
            size = 0;
        }
    }
}
