import com.dsh.aprsmini.Afsk1200;
import com.dsh.aprsmini.AfskDemod;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Desktop round-trip harness for the streaming AFSK 1200 demodulator.
 *
 * <p>Runs on a plain JVM: the modem, AX.25 codec and demodulator are free of
 * Android imports on purpose. Modulates known TNC2 packets and checks that the
 * demodulator returns them unchanged, including back-to-back frames, an
 * attenuated noisy signal, and a silence case that must not invent packets.
 *
 * <p>Usage: {@code powershell -ExecutionPolicy Bypass -File tools\selftest.ps1}
 */
public class AfskSelfTest {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        roundTrip("单包位置报文", "BI7FFO-5>APRS,WIDE1-1:!3113.82N/12128.42E>088/036/A=000033 test");
        roundTrip("定向消息", "BI7FFO-5>APRS: :BG4ABC   :hello there{12");
        roundTrip("UTF-8 长注释", "BI7FFO-5>APRS,WIDE1-2:!3113.82N/12128.42E>"
                + "中文注释 test 1234567890 中文注释 test 1234567890");
        backToBack();
        attenuated();
        exhaustiveWindow();
        silence();

        System.out.println();
        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void roundTrip(String label, String tnc2) {
        short[] pcm = Afsk1200.modulate(tnc2, 48000, 200, 40);
        if (pcm == null) {
            fail(label, "modulate 返回 null");
            return;
        }
        check(label, decode(pcm, 1.0, 0), tnc2);
    }

    private static void backToBack() {
        String a = "BI7FFO-5>APRS,WIDE1-1:!3113.82N/12128.42E>088/036/A=000033 first";
        String b = "BI7FFO-5>APRS,WIDE1-1:>status second";
        short[] p1 = Afsk1200.modulate(a, 48000, 100, 40);
        short[] p2 = Afsk1200.modulate(b, 48000, 100, 40);
        short[] both = new short[p1.length + p2.length];
        System.arraycopy(p1, 0, both, 0, p1.length);
        System.arraycopy(p2, 0, both, p1.length, p2.length);
        List<String> got = decode(both, 1.0, 0);
        boolean ok = got.size() == 2 && got.get(0).equals(a) && got.get(1).equals(b);
        report("背靠背两帧都要解出", ok, got.toString(), a + " || " + b);
    }

    private static void attenuated() {
        String tnc2 = "BI7FFO-5>APRS,WIDE1-1:!3113.82N/12128.42E>088/036/A=000033 noisy";
        short[] pcm = Afsk1200.modulate(tnc2, 48000, 200, 40);
        check("衰减到 1/4 并叠加噪声", decode(pcm, 0.25, 900), tnc2);
    }

    /**
     * The optional exhaustive decoder rescans a 1.8 s window out of the raw
     * ring; this reproduces that window (packet buried in light noise).
     */
    private static void exhaustiveWindow() {
        String tnc2 = "BI7FFO-5>APRS,WIDE1-1:!3113.82N/12128.42E>088/036/A=000033 window";
        short[] pcm = Afsk1200.modulate(tnc2, 48000, 200, 40);
        short[] window = new short[48000 * 18 / 10];
        Random random = new Random(3);
        for (int i = 0; i < window.length; i++) {
            window[i] = (short) (random.nextInt(80) - 40);
        }
        int offset = 9600;
        for (int i = 0; i < pcm.length && offset + i < window.length; i++) {
            int v = window[offset + i] + (int) (pcm[i] * 0.5);
            window[offset + i] = (short) Math.max(Short.MIN_VALUE,
                    Math.min(Short.MAX_VALUE, v));
        }
        String got = Afsk1200.demodulate(window, 48000);
        report("穷举窗口解码（1.8 s 含噪）", tnc2.equals(got),
                String.valueOf(got), tnc2);
    }

    private static void silence() {
        short[] pcm = new short[48000 * 2];
        Random random = new Random(7);
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) random.nextInt(400);
        }
        List<String> got = decode(pcm, 1.0, 0);
        report("静音/底噪不得出假包", got.isEmpty(), got.toString(), "[]");
    }

    private static List<String> decode(short[] pcm, double gain, int noiseAmplitude) {
        AfskDemod demod = new AfskDemod(48000);
        Random random = new Random(42);
        List<String> out = new ArrayList<>();
        for (short sample : pcm) {
            double value = sample * gain;
            if (noiseAmplitude > 0) {
                value += (random.nextDouble() * 2 - 1) * noiseAmplitude;
            }
            String packet = demod.feed((short) Math.max(Short.MIN_VALUE,
                    Math.min(Short.MAX_VALUE, Math.round(value))));
            if (packet != null) {
                out.add(packet);
            }
        }
        return out;
    }

    private static void check(String label, List<String> got, String expected) {
        boolean ok = got.size() == 1 && got.get(0).equals(expected);
        report(label, ok, got.toString(), expected);
    }

    private static void report(String label, boolean ok, String got, String expected) {
        if (ok) {
            passed++;
            System.out.println("PASS  " + label);
        } else {
            failed++;
            System.out.println("FAIL  " + label);
            System.out.println("      got:      " + got);
            System.out.println("      expected: " + expected);
        }
    }

    private static void fail(String label, String message) {
        failed++;
        System.out.println("FAIL  " + label + ": " + message);
    }
}
