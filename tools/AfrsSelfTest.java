import com.dsh.aprsmini.AprsPacket;

/**
 * Desktop checks for the AFRS (APRS Automatic Frequency Reporting System) field
 * that goes into the start of a position comment: the 10-byte frequency plus the
 * optional tone and offset of the second 10-byte group.
 *
 * <p>Covers the two frequency shapes (FFF.FFFMHz and the band-letter form for
 * microwaves), Tnnn tone (tenths dropped) and the oXXX offset in 10 kHz steps,
 * input normalisation, the "do not duplicate an existing field" rule and the
 * packet builder, so a regression shows up without a radio.
 *
 * <p>Usage: {@code powershell -ExecutionPolicy Bypass -File tools\selftest.ps1}
 */
public final class AfrsSelfTest {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        frequencies();
        tones();
        offsets();
        ranges();
        comments();
        packet();

        System.out.println();
        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void frequencies() {
        field("kHz 形式", "439.5", "439.500MHz");
        field("已带单位", "439.500MHz", "439.500MHz");
        field("大小写与空格", " 145.500 mhz ", "145.500MHz");
        field("两位小数", "146.52", "146.520MHz");
        field("三段式补零", "29.6", "029.600MHz");
        field("1296 MHz", "1296", "A96.000MHz");
        field("2400 MHz", "2400", "C00.000MHz");
        field("5800 MHz", "5800", "G00.000MHz");
        field("2400.5 MHz", "2400.5", "C00.500MHz");
        field("5830 MHz", "5830", "G30.000MHz");
        field("10368 MHz", "10368", "J68.000MHz");
        field("千兆无字母段", "1000", "");
        field("GHz 写法拒绝", "5.8GHz", "");
        field("非数字", "abc", "");
        field("空值", "", "");
        field("低于 1 MHz", "0.5", "");
        field("超范围", "25000", "");
        field("全角数字", "４３９.５", "439.500MHz");
        field("全角句点", "439。5", "439.500MHz");
        field("逗号小数", "439,5", "439.500MHz");
        field("中文单位", "439.5兆", "439.500MHz");
        field("kHz 整数", "439500", "439.500MHz");
        field("kHz 后缀", "439500kHz", "439.500MHz");
    }

    private static void tones() {
        tone("一位小数", "88.5", "T088");
        tone("已带 T", "T088", "T088");
        tone("带单位", "88.5Hz", "T088");
        tone("整数", "67", "T067");
        tone("107.2", "107.2", "T107");
        tone("71.9", "71.9", "T071");
        tone("三位数", "150", "T150");
        tone("低于范围", "55", "");
        tone("高于范围", "300", "");
        tone("非数字", "abc", "");
        tone("空值", "", "");
        tone("十分之一写法", "885", "T088");
        tone("1072 写法", "1072", "T107");
        tone("全角小数", "８８.５", "T088");
        tone("逗号小数", "88,5", "T088");
        tone("kHz 单位", "0.0885k", "T088");
        narrow("窄带小写", "88.5", "t088");
        narrow("输入已带 T 也变窄带", "T088", "t088");
        dcs("三位码", "256", "D256");
        dcs("前导零", "023", "D023");
        dcs("已带 D", "d256", "D256");
        dcs("零无效", "0", "");
        dcs("超四位", "1234", "");
        dcs("非数字", "abc", "");
        dcsFull("窄带数字", "256", true, false, "d256");
        dcsFull("反相数字", "023", false, true, "D023I");
        dcsFull("窄带且反相", "023", true, true, "d023I");
    }

    private static void ranges() {
        range("默认公里", "25", "R25k");
        range("k 后缀", "25k", "R25k");
        range("km 后缀", "25km", "R25k");
        range("中文公里", "25公里", "R25k");
        range("英里", "25m", "R25m");
        range("英里 mi", "25mi", "R25m");
        range("补零", "7", "R07k");
        range("零", "0", "");
        range("超过 99", "100", "");
        range("非数字", "abc", "");
        range("空值", "", "");
    }

    private static void offsets() {
        offset("正 5 MHz", "5", "+500");
        offset("带加号", "+5", "+500");
        offset("负 5 MHz", "-5", "-500");
        offset("600 kHz", "0.6", "+060");
        offset("负 600 kHz", "-0.6", "-060");
        offset("1 MHz", "1", "+100");
        offset("零即强制同频", "0", "-000");
        offset("10 kHz 步进上界", "990", "+990");
        offset("超过 9.9 MHz", "999", "");
        offset("非数字", "abc", "");
        offset("空值", "", "");
        offset("全角加号", "＋5", "+500");
        offset("全角数字", "５", "+500");
        offset("Unicode 减号", "−5", "-500");
        offset("kHz 后缀", "600k", "+060");
        offset("MHz 后缀", "-5MHz", "-500");
        offset("小数即 MHz", "5.5", "+550");
        offset("裸 oXXX 形式", "600", "+600");
        offset("小数过宽", "10.5", "");
    }

    private static void comments() {
        comment("只发频率", "439.5", "", "", "439.500MHz");
        comment("频率加注释", "439.5", "", "", "守听中", "439.500MHz 守听中");
        comment("频率亚音频差", "439.5", "88.5", "-5", "守听",
                "439.500MHz T088 -500 守听");
        comment("只有亚音", "439.5", "88.5", "", "", "439.500MHz T088");
        comment("只有频差", "439.5", "", "+5", "", "439.500MHz +500");
        comment("无频率则都不发", "", "88.5", "-5", "守听", "守听");
        comment("未配置", "", "", "", "守听中", "守听中");
        comment("注释已含频率", "439.5", "88.5", "-5", "146.52 MHz 守听",
                "146.52 MHz 守听");
        comment("非法频率忽略", "abc", "88.5", "-5", "守听中", "守听中");
        commentFull("全参数", "439.575", "88.5", false, "-5", "25", "守听",
                "439.575MHz T088 -500 R25k 守听");
        commentFull("窄带全参数", "439.575", "88.5", true, "-5", "25", "",
                "439.575MHz t088 -500 R25k");
        commentFull("只有覆盖半径", "439.5", "", false, "", "25", "", "439.500MHz R25k");
        commentFull("无频率则都不发", "", "88.5", true, "-5", "25", "守听", "守听");
        String dcsField = AprsPacket.afrsField("439.575", "256", false, true, "-5", "25");
        report("数字亚音整段", "439.575MHz D256 -500 R25k".equals(dcsField),
                "'439.575MHz D256 -500 R25k'", dcsField);
    }

    private static void commentFull(String label, String freq, String tone, boolean narrow,
                                    String offset, String range, String text, String want) {
        String got = AprsPacket.commentWithFrequency(freq, tone, narrow, offset, range, text);
        report(label, want.equals(got),
                "freq='" + freq + "' tone='" + tone + "' narrow=" + narrow
                        + " off='" + offset + "' range='" + range
                        + "' text='" + text + "' -> '" + want + "'", got);
    }

    private static void packet() {
        String comment = AprsPacket.commentWithFrequency("439.575", "88.5", true, "-5", "25", "守听中");
        String info = AprsPacket.positionInfo(31.2236, 121.4723, '/', '>', 0d,
                comment, false, 0, 0);
        boolean ok = info.startsWith("!3113.42N/12128.34E>")
                && info.endsWith(" 439.575MHz t088 -500 R25k 守听中");
        report("报文组装", ok, "位置字段 + 空格 + '439.575MHz t088 -500 R25k 守听中'", info);
    }

    private static void field(String label, String in, String want) {
        String got = AprsPacket.afrsFrequency(in);
        boolean ok = want.equals(got);
        // Every non-empty field must be exactly the 10 bytes AFRS specifies.
        if (ok && !want.isEmpty() && want.length() != 10) {
            ok = false;
            got = got + " (长度 " + want.length() + ")";
        }
        report("频率 " + label, ok, "'" + in + "' -> '" + want + "'", got);
    }

    private static void tone(String label, String in, String want) {
        String got = AprsPacket.afrsTone(in);
        report("亚音 " + label, want.equals(got), "'" + in + "' -> '" + want + "'", got);
    }

    private static void narrow(String label, String in, String want) {
        String got = AprsPacket.afrsTone(in, true);
        report("窄带 " + label, want.equals(got), "'" + in + "' -> '" + want + "'", got);
    }

    private static void range(String label, String in, String want) {
        String got = AprsPacket.afrsRange(in);
        report("覆盖半径 " + label, want.equals(got), "'" + in + "' -> '" + want + "'", got);
    }

    private static void dcs(String label, String in, String want) {
        String got = AprsPacket.afrsDcs(in);
        report("数字亚音 " + label, want.equals(got), "'" + in + "' -> '" + want + "'", got);
    }

    private static void dcsFull(String label, String in, boolean narrow, boolean inverted,
                                String want) {
        String got = AprsPacket.afrsDcs(in, narrow, inverted);
        report("数字亚音 " + label, want.equals(got),
                "narrow=" + narrow + " inverted=" + inverted + " -> '" + want + "'", got);
    }

    private static void offset(String label, String in, String want) {
        String got = AprsPacket.afrsOffset(in);
        report("频差 " + label, want.equals(got), "'" + in + "' -> '" + want + "'", got);
    }

    private static void comment(String label, String freq, String tone, String offset,
                                String want) {
        comment(label, freq, tone, offset, "", want);
    }

    private static void comment(String label, String freq, String tone, String offset,
                                String text, String want) {
        String got = AprsPacket.commentWithFrequency(freq, tone, offset, text);
        report(label, want.equals(got),
                "freq='" + freq + "' tone='" + tone + "' off='" + offset
                        + "' text='" + text + "' -> '" + want + "'", got);
    }

    private static void report(String label, boolean ok, String want, String got) {
        if (ok) {
            passed++;
            System.out.println("PASS " + label);
        } else {
            failed++;
            System.out.println("FAIL " + label);
            System.out.println("     want " + want);
            System.out.println("     got  " + got);
        }
    }
}
