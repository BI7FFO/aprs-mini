package com.dsh.aprsmini;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java APRS-IS packet construction. Keeping this class free of Android
 * imports makes the wire format testable on a desktop JVM.
 */
public final class AprsPacket {

    public static final String DESTINATION = "APRS";
    public static final String[] Q_CONSTRUCTS = {
            "qAC", "qAX", "qAU", "qAo", "qAO", "qAS", "qAr", "qAR", "qAZ", "qAI"
    };
    public static final int MAX_INFO_BYTES = 255;
    public static final int MAX_COMMENT_BYTES = 120;

    private AprsPacket() {
    }

    public static String normalizeCallsign(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase(Locale.US);
    }

    public static boolean isValidCallsign(String raw) {
        String c = normalizeCallsign(raw);
        return c.matches("[A-Z0-9]{1,7}");
    }

    public static String normalizeSsid(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase(Locale.US);
    }

    public static boolean isValidSsid(String ssid) {
        String s = normalizeSsid(ssid);
        return s.isEmpty() || s.matches("[A-Z0-9]{1,2}");
    }

    /**
     * Empty means no textual SSID at all (source stays CALL, never CALL-0).
     * AX.25 has no separate "absent" bit: an empty SSID would have to be
     * encoded as field 0, indistinguishable from an explicit -0. Therefore
     * empty and alphanumeric SSIDs are APRS-IS-only; only explicit 0..15 can
     * be sent over audio.
     */
    public static boolean isAudioCompatibleSsid(String ssid) {
        String s = normalizeSsid(ssid);
        if (s.isEmpty() || !s.matches("\\d{1,2}")) {
            return false;
        }
        int value = Integer.parseInt(s);
        return value >= 0 && value <= 15;
    }

    public static boolean isValidSource(String base, String ssid) {
        String c = normalizeCallsign(base);
        String s = normalizeSsid(ssid);
        if (!isValidCallsign(c) || !isValidSsid(s)) {
            return false;
        }
        return source(c, s).length() <= 9;
    }

    public static String source(String base, String ssid) {
        String s = normalizeSsid(ssid);
        String c = normalizeCallsign(base);
        return s.isEmpty() ? c : c + "-" + s;
    }

    public static boolean isValidSource(String base, int ssid) {
        return isValidSource(base, String.valueOf(ssid));
    }

    public static String source(String base, int ssid) {
        return source(base, String.valueOf(ssid));
    }

    /** Standard APRS-IS passcode hash. */
    public static int passcode(String base) {
        String call = normalizeCallsign(base);
        int hash = 0x73e2;
        for (int i = 0; i < call.length(); i += 2) {
            hash ^= call.charAt(i) << 8;
            if (i + 1 < call.length()) {
                hash ^= call.charAt(i + 1);
            }
        }
        return hash & 0x7fff;
    }

    public static boolean isQConstruct(String token) {
        if (token == null) {
            return false;
        }
        for (String q : Q_CONSTRUCTS) {
            if (q.equals(token)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Normal paths are uppercased. q constructs are case-sensitive and are
     * preserved exactly as one of Q_CONSTRUCTS; everything else in the path
     * is a normal AX.25 alias/callsign and is uppercased.
     */
    public static String normalizePath(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return "";
        }
        String[] parts = value.split(",", -1);
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            String token = part.trim();
            if (token.isEmpty()) {
                return null;
            }
            if (!isQConstruct(token)) {
                token = token.toUpperCase(Locale.US);
                if (!token.matches("[A-Z0-9][A-Z0-9\\-*]{0,8}")) {
                    return null;
                }
            }
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(token);
        }
        return out.length() == 0 ? "" : out.toString();
    }

    public static String normalizeDestination(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase(Locale.US);
    }

    public static boolean isValidDestination(String raw) {
        String dest = normalizeDestination(raw);
        return dest.matches("[A-Z0-9]{1,6}");
    }

    /** The q token itself is case-sensitive and must be one of Q_CONSTRUCTS. */
    public static String normalizeQConstruct(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        return isQConstruct(value) ? value : null;
    }

    /**
     * Append a selected q construct and a call sign. Manual q constructs are an
     * advanced simulation; APRS-IS may rewrite or reject them.
     */
    public static String applyQConstruct(String path, String qType, String call) {
        String q = normalizeQConstruct(qType);
        if (q == null) {
            return path == null ? "" : path;
        }
        String suffix = q;
        if (call != null && !call.trim().isEmpty()) {
            suffix += "," + call.trim().toUpperCase(Locale.US);
        }
        String base = path == null ? "" : path.trim();
        if (!base.isEmpty()) {
            for (String part : base.split(",")) {
                if (isQConstruct(part.trim())) {
                    return base;
                }
            }
        }
        return base.isEmpty() ? suffix : base + "," + suffix;
    }

    public static String sanitizeComment(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        boolean lastSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t') {
                c = ' ';
            }
            if (c < 0x20 || c == 0x7f) {
                continue;
            }
            if (c == ' ') {
                if (lastSpace) {
                    continue;
                }
                lastSpace = true;
            } else {
                lastSpace = false;
            }
            out.append(c);
        }
        return out.toString().trim();
    }

    /** Unit written with a number, so "600 kHz" and "0.6 MHz" mean the same. */
    private static final int UNIT_NONE = 0;
    private static final int UNIT_MHZ = 1;
    private static final int UNIT_KHZ = 2;
    private static final int UNIT_HZ = 3;

    /** A parsed number plus the unit, and whether it was written with a decimal. */
    private static final class Quantity {
        final double value;
        final int unit;
        final boolean decimal;

        Quantity(double value, int unit, boolean decimal) {
            this.value = value;
            this.unit = unit;
            this.decimal = decimal;
        }
    }

    /**
     * AFRS band letters for frequencies at or above 1 GHz, where the plain
     * FFF.FFFMHz form runs out of digits. Each letter stands for a 100 MHz block
     * starting at the base: A96.000MHz is 1296 MHz, J68.000MHz is 10368 MHz.
     */
    private static final char[] AFRS_LETTERS = {
            'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J', 'K', 'L', 'M', 'N', 'O'
    };
    private static final double[] AFRS_BASES = {
            1200d, 2300d, 2400d, 3400d, 5600d, 5700d, 5800d,
            10100d, 10200d, 10300d, 10400d, 10500d, 24000d, 24100d, 24200d
    };

    /**
     * Build the AFRS 10-byte frequency field that belongs at the very start of a
     * position comment (see http://aprs.org/info/freqspec.txt), or "" when the
     * text is not a usable voice frequency.
     *
     * <p>"439.5", "439.500", "439.500MHz", "439,5", "439.5兆" and "439500" (typed
     * in kHz) all become "439.500MHz": three decimals, exactly 10 bytes, "MHz"
     * with the case the spec requires on transmit. Values the FFF.FFFMHz form
     * cannot hold use the band letters, so 1296 MHz becomes "A96.000MHz".</p>
     */
    public static String afrsFrequency(String raw) {
        Quantity quantity = parseQuantity(raw);
        if (quantity == null) {
            return "";
        }
        double mhz = quantity.value;
        if (quantity.unit == UNIT_KHZ) {
            mhz /= 1000d;
        } else if (quantity.unit == UNIT_HZ) {
            mhz /= 1000000d;
        } else if (quantity.unit == UNIT_NONE && !quantity.decimal && mhz >= 100000d) {
            // A bare six-digit number is a frequency in kHz, not 439500 MHz.
            mhz /= 1000d;
        }
        if (Double.isNaN(mhz) || mhz <= 0d) {
            return "";
        }
        String field = "";
        if (mhz < 1000d) {
            if (mhz < 1d) {
                return "";
            }
            field = String.format(Locale.US, "%07.3f", mhz) + "MHz";
        } else {
            for (int i = 0; i < AFRS_BASES.length; i++) {
                double offset = mhz - AFRS_BASES[i];
                if (offset >= 0d && offset < 100d) {
                    field = String.format(Locale.US, "%c%06.3f", AFRS_LETTERS[i], offset) + "MHz";
                    break;
                }
            }
        }
        // Anything that does not land on exactly 10 bytes is not AFRS: refuse it
        // rather than shift every following byte of the comment.
        return field.length() == 10 ? field : "";
    }

    /** True when the comment already opens with an AFRS field. */
    public static boolean commentOpensWithFrequency(String comment) {
        return comment != null && comment.matches("^[A-O]?\\d{2,3}\\.\\d{2,3}\\s?MHz.*");
    }

    /**
     * AFRS CTCSS tone in the Tnnn form: the tenths of a hertz are dropped, so
     * 88.5 Hz is "T088" and 67.0 Hz is "T067". "88.5", "88.5Hz", "T088", "885"
     * and "1072" (the tenths form tone charts use) are all accepted; anything
     * outside 60-260 Hz is not a CTCSS tone. A lower-case "t" means narrow
     * modulation, which is the spec's only way to say it.
     */
    public static String afrsTone(String raw, boolean narrow) {
        String s = foldAscii(raw).trim();
        if (s.isEmpty()) {
            return "";
        }
        if (s.charAt(0) == 'T' || s.charAt(0) == 't') {
            s = s.substring(1).trim();
        }
        Quantity quantity = parseQuantity(s);
        if (quantity == null) {
            return "";
        }
        double hz = quantity.value;
        if (quantity.unit == UNIT_KHZ) {
            hz *= 1000d;
        } else if (quantity.unit == UNIT_MHZ) {
            hz *= 1000000d;
        } else if (hz > 260d && hz <= 2600d) {
            // "885" / "1072" are tenths of a hertz; no real tone is above 260.
            hz /= 10d;
        }
        int whole = (int) Math.floor(hz + 0.0001d);
        if (whole < 60 || whole > 260) {
            return "";
        }
        return String.format(Locale.US, narrow ? "t%03d" : "T%03d", whole);
    }

    public static String afrsTone(String raw) {
        return afrsTone(raw, false);
    }

    /**
     * AFRS DCS (digital squelch) code in the Dnnn form: three digits, always
     * upper case, e.g. "D256". The same input field is used, so the mode is what
     * decides whether a number is a CTCSS tone or a DCS code.
     *
     * <p>Lower case means narrow, same as the tone form. A trailing "I" marks the
     * inverted polarity, which is how radio codeplugs write it (D023I); AFRS has
     * no field for that, so it is an explicit extension of this app.</p>
     */
    public static String afrsDcs(String raw, boolean narrow, boolean inverted) {
        String s = foldAscii(raw).trim().toUpperCase(Locale.US);
        if (s.isEmpty()) {
            return "";
        }
        if (s.startsWith("D")) {
            s = s.substring(1).trim();
        }
        if (!s.matches("\\d{1,3}")) {
            return "";
        }
        int code = Integer.parseInt(s);
        if (code <= 0) {
            return "";
        }
        String letter = narrow ? "d" : "D";
        return letter + String.format(Locale.US, "%03d", code) + (inverted ? "I" : "");
    }

    public static String afrsDcs(String raw) {
        return afrsDcs(raw, false, false);
    }

    /** Whichever of the two squelch forms the tone field is currently set to. */
    public static String afrsToneField(String rawTone, boolean narrow, boolean dcs) {
        return afrsToneField(rawTone, narrow, dcs, false);
    }

    public static String afrsToneField(String rawTone, boolean narrow, boolean dcs, boolean inverted) {
        return dcs ? afrsDcs(rawTone, narrow, inverted) : afrsTone(rawTone, narrow);
    }

    /**
     * AFRS range ("R25k", "R07m"): the repeater's nominal coverage, in kilometres
     * with a "k" suffix or miles with an "m" one. Two digits by definition, and a
     * bare number is read as kilometres, which is what a Chinese operator means.
     */
    public static String afrsRange(String raw) {
        String s = foldAscii(raw).trim().replace(" ", "").toLowerCase(Locale.US);
        if (s.isEmpty()) {
            return "";
        }
        char unit = 'k';
        // Longest suffixes first: "km" must win over its trailing "m".
        String[] kilometres = {"公里", "千米", "km", "k"};
        String[] miles = {"英里", "mi", "ml", "m"};
        for (String suffix : kilometres) {
            if (s.endsWith(suffix)) {
                s = s.substring(0, s.length() - suffix.length());
                break;
            }
        }
        if (!s.matches("\\d{1,2}")) {
            for (String suffix : miles) {
                if (s.endsWith(suffix)) {
                    unit = 'm';
                    s = s.substring(0, s.length() - suffix.length());
                    break;
                }
            }
        }
        if (!s.matches("\\d{1,2}")) {
            return "";
        }
        int value = Integer.parseInt(s);
        if (value < 1 || value > 99) {
            return "";
        }
        return String.format(Locale.US, "R%02d%c", value, unit);
    }

    /**
     * AFRS offset, always four characters: "+500" is +5.000 MHz, "+060" is
     * +600 kHz and "-000" is forced simplex. The spec counts in 10 kHz steps, so
     * a bare whole number of 10 or more is read as those steps ("600" = 6 MHz)
     * while a decimal or a unit is read as written ("0.6", "600k", "-5MHz").
     */
    public static String afrsOffset(String raw) {
        Quantity quantity = parseQuantity(raw);
        if (quantity == null) {
            return "";
        }
        if (quantity.unit == UNIT_KHZ) {
            return afrsOffsetMegahertzValue(quantity.value / 1000d);
        }
        if (quantity.unit == UNIT_HZ) {
            return afrsOffsetMegahertzValue(quantity.value / 1000000d);
        }
        if (quantity.unit == UNIT_NONE && !quantity.decimal && Math.abs(quantity.value) >= 10d) {
            return afrsOffsetSteps(Math.round(quantity.value));
        }
        return afrsOffsetMegahertzValue(quantity.value);
    }

    /** The offset in MHz for the UI preview, e.g. "-5.000". */
    public static String afrsOffsetMegahertz(String raw) {
        String field = afrsOffset(raw);
        if (field.isEmpty()) {
            return "";
        }
        int steps = Integer.parseInt(field.substring(1));
        if (field.charAt(0) == '-') {
            steps = -steps;
        }
        return steps == 0 ? "0.000" : String.format(Locale.US, "%+.3f", steps / 100d);
    }

    private static String afrsOffsetSteps(long steps) {
        long magnitude = Math.abs(steps);
        if (magnitude > 990L) {
            return "";
        }
        if (magnitude == 0L) {
            return "-000";
        }
        return (steps < 0 ? "-" : "+") + String.format(Locale.US, "%03d", magnitude);
    }

    private static String afrsOffsetMegahertzValue(double mhz) {
        long steps = Math.round(mhz * 100d);
        if (Math.abs(steps) > 990L) {
            return "";
        }
        return afrsOffsetSteps(steps);
    }

    /**
     * Folds the look-alikes people actually type into ASCII: full-width digits and
     * punctuation, the minus sign U+2212 and the various dashes, and the
     * ideographic full stop when it is used as a decimal point.
     */
    private static String foldAscii(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '０' && c <= '９') {
                out.append((char) ('0' + (c - '０')));
            } else if (c >= 'Ａ' && c <= 'Ｚ') {
                out.append((char) ('A' + (c - 'Ａ')));
            } else if (c >= 'ａ' && c <= 'ｚ') {
                out.append((char) ('a' + (c - 'ａ')));
            } else if (c == '．' || c == '。') {
                out.append('.');
            } else if (c == '，') {
                out.append(',');
            } else if (c == '＋') {
                out.append('+');
            } else if (c == '－' || c == '−' || c == '–' || c == '—' || c == '﹣') {
                out.append('-');
            } else if (c == '　') {
                out.append(' ');
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Parses "5", "-5", "0.6", "600k", "5MHz", "88.5Hz" into value plus unit. */
    private static Quantity parseQuantity(String raw) {
        String s = foldAscii(raw).replace(" ", "").replace("\t", "").trim();
        if (s.isEmpty()) {
            return null;
        }
        String lower = s.toLowerCase(Locale.US);
        int unit = UNIT_NONE;
        String suffix = "";
        if (lower.endsWith("mhz")) {
            unit = UNIT_MHZ;
            suffix = "mhz";
        } else if (lower.endsWith("兆赫")) {
            unit = UNIT_MHZ;
            suffix = "兆赫";
        } else if (lower.endsWith("khz")) {
            unit = UNIT_KHZ;
            suffix = "khz";
        } else if (lower.endsWith("千赫")) {
            unit = UNIT_KHZ;
            suffix = "千赫";
        } else if (lower.endsWith("hz")) {
            unit = UNIT_HZ;
            suffix = "hz";
        } else if (lower.endsWith("兆") || lower.endsWith("m")) {
            unit = UNIT_MHZ;
            suffix = lower.substring(lower.length() - 1);
        } else if (lower.endsWith("千") || lower.endsWith("k")) {
            unit = UNIT_KHZ;
            suffix = lower.substring(lower.length() - 1);
        }
        if (!suffix.isEmpty()) {
            s = s.substring(0, s.length() - suffix.length());
        }
        s = s.trim().replace(',', '.');
        if (!s.matches("[+-]?\\d{1,7}(\\.\\d{1,4})?")) {
            return null;
        }
        double value;
        try {
            value = Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
        return new Quantity(value, unit, s.indexOf('.') >= 0);
    }

    /**
     * The complete AFRS field: the 10-byte frequency, then the optional tone,
     * offset and nominal range of the second group in the order the spec's
     * typical entry uses ("FFF.FFFMHz Tnnn +500 RXXm"). Everything after the
     * frequency is dropped when there is no frequency to attach it to.
     */
    public static String afrsField(String rawFrequency, String rawTone, boolean narrowTone,
                                   boolean dcsTone, boolean invertedTone,
                                   String rawOffset, String rawRange) {
        String frequency = afrsFrequency(rawFrequency);
        if (frequency.isEmpty()) {
            return "";
        }
        String tone = afrsToneField(rawTone, narrowTone, dcsTone, invertedTone);
        String offset = afrsOffset(rawOffset);
        String range = afrsRange(rawRange);
        StringBuilder field = new StringBuilder(frequency);
        if (!tone.isEmpty()) {
            field.append(' ').append(tone);
        }
        if (!offset.isEmpty()) {
            field.append(' ').append(offset);
        }
        if (!range.isEmpty()) {
            field.append(' ').append(range);
        }
        return field.toString();
    }

    public static String afrsField(String rawFrequency, String rawTone, boolean narrowTone,
                                   boolean dcsTone, String rawOffset, String rawRange) {
        return afrsField(rawFrequency, rawTone, narrowTone, dcsTone, false, rawOffset, rawRange);
    }

    public static String afrsField(String rawFrequency, String rawTone, boolean narrowTone,
                                   String rawOffset, String rawRange) {
        return afrsField(rawFrequency, rawTone, narrowTone, false, false, rawOffset, rawRange);
    }

    public static String afrsField(String rawFrequency, String rawTone, String rawOffset) {
        return afrsField(rawFrequency, rawTone, false, false, false, rawOffset, "");
    }

    /**
     * Prepend the AFRS field to a comment, leaving the comment untouched when it
     * already carries one or when no usable frequency was configured.
     */
    public static String commentWithFrequency(String rawFrequency, String rawTone, boolean narrowTone,
                                              boolean dcsTone, boolean invertedTone,
                                              String rawOffset, String rawRange, String rawComment) {
        String comment = sanitizeComment(rawComment);
        if (commentOpensWithFrequency(comment)) {
            return comment;
        }
        String field = afrsField(rawFrequency, rawTone, narrowTone, dcsTone, invertedTone,
                rawOffset, rawRange);
        if (field.isEmpty()) {
            return comment;
        }
        return comment.isEmpty() ? field : field + " " + comment;
    }

    public static String commentWithFrequency(String rawFrequency, String rawTone, boolean narrowTone,
                                              boolean dcsTone, String rawOffset, String rawRange,
                                              String rawComment) {
        return commentWithFrequency(rawFrequency, rawTone, narrowTone, dcsTone, false, rawOffset,
                rawRange, rawComment);
    }

    public static String commentWithFrequency(String rawFrequency, String rawTone, boolean narrowTone,
                                              String rawOffset, String rawRange, String rawComment) {
        return commentWithFrequency(rawFrequency, rawTone, narrowTone, false, false, rawOffset,
                rawRange, rawComment);
    }

    public static String commentWithFrequency(String rawFrequency, String rawTone,
                                              String rawOffset, String rawComment) {
        return commentWithFrequency(rawFrequency, rawTone, false, false, false, rawOffset, "",
                rawComment);
    }

    public static int utf8Length(String s) {
        return s == null ? 0 : s.getBytes(StandardCharsets.UTF_8).length;
    }

    public static String truncateUtf8(String s, int maxBytes) {
        if (s == null || maxBytes <= 0) {
            return "";
        }
        if (utf8Length(s) <= maxBytes) {
            return s;
        }
        int bytes = 0;
        int end = 0;
        while (end < s.length()) {
            int cp = s.codePointAt(end);
            int n = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + n > maxBytes) {
                break;
            }
            bytes += n;
            end += Character.charCount(cp);
        }
        return s.substring(0, end);
    }

    private static String latPart(double lat) {
        char hemi = lat >= 0 ? 'N' : 'S';
        long hundredths = Math.round(Math.abs(lat) * 60.0 * 100.0);
        int deg = (int) (hundredths / 6000);
        int rem = (int) (hundredths % 6000);
        int min = rem / 100;
        int hun = rem % 100;
        return String.format(Locale.US, "%02d%02d.%02d%c", deg, min, hun, hemi);
    }

    private static String lonPart(double lon) {
        char hemi = lon >= 0 ? 'E' : 'W';
        long hundredths = Math.round(Math.abs(lon) * 60.0 * 100.0);
        int deg = (int) (hundredths / 6000);
        int rem = (int) (hundredths % 6000);
        int min = rem / 100;
        int hun = rem % 100;
        return String.format(Locale.US, "%03d%02d.%02d%c", deg, min, hun, hemi);
    }

    public static String altitudeExtension(double altitudeMeters) {
        if (Double.isNaN(altitudeMeters) || Double.isInfinite(altitudeMeters)) {
            return "";
        }
        long feet = Math.round(altitudeMeters * 3.280839895);
        if (feet < -99999L || feet > 999999L) {
            return "";
        }
        // Below sea level the field stays six characters wide: '-' plus five digits.
        return String.format(Locale.US, "/A=%06d", feet);
    }

    public static String utcTimestamp(long epochMillis) {
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat(
                "ddHHmm'z'", Locale.US);
        format.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return format.format(new java.util.Date(epochMillis));
    }

    /**
     * Build an uncompressed APRS position report. When includeMotion is true,
     * the report uses the timestamped '@' form and a course/speed extension:
     * @DDHHMMzDDMM.hhN/DDDMM.hhW>CCC/SSS/A=... comment
     */
    public static String positionInfo(double lat, double lon, char table, char symbol,
                                      double altitudeMeters, String rawComment,
                                      boolean includeMotion, int course, int speedKnots) {
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            throw new IllegalArgumentException("坐标超出范围");
        }
        String latPart = latPart(lat);
        String lonPart = lonPart(lon);
        String alt = altitudeExtension(altitudeMeters);
        String comment = sanitizeComment(rawComment);
        String prefix;
        String motion = "";
        if (includeMotion) {
            int c = Math.round(course) % 360;
            if (c < 0) {
                c += 360;
            }
            int s = Math.max(0, Math.min(999, Math.round(speedKnots)));
            prefix = "@" + utcTimestamp(System.currentTimeMillis())
                    + latPart + table + lonPart + symbol;
            motion = String.format(Locale.US, "%03d/%03d", c, s);
        } else {
            prefix = "!" + latPart + table + lonPart + symbol;
        }
        int baseBytes = utf8Length(prefix) + utf8Length(motion);
        int altBytes = utf8Length(alt);
        int room = MAX_INFO_BYTES - baseBytes - altBytes - (comment.isEmpty() ? 0 : 1);
        if (room < 0) {
            alt = "";
            room = MAX_INFO_BYTES - baseBytes - (comment.isEmpty() ? 0 : 1);
        }
        room = Math.min(room, MAX_COMMENT_BYTES);
        String trimmed = truncateUtf8(comment, Math.max(0, room));
        StringBuilder info = new StringBuilder(prefix);
        info.append(motion);
        if (!alt.isEmpty()) {
            info.append(alt);
        }
        if (!trimmed.isEmpty()) {
            info.append(' ').append(trimmed);
        }
        return info.toString();
    }

    public static String positionInfo(double lat, double lon, char table, char symbol,
                                      double altitudeMeters, String rawComment) {
        return positionInfo(lat, lon, table, symbol, altitudeMeters, rawComment,
                false, 0, 0);
    }

    public static String tnc2(String source, String destination, String path, String info) {
        String dest = normalizeDestination(destination);
        if (!isValidDestination(dest)) {
            dest = DESTINATION;
        }
        StringBuilder packet = new StringBuilder();
        packet.append(source).append('>').append(dest);
        if (path != null && !path.trim().isEmpty()) {
            packet.append(',').append(path.trim());
        }
        packet.append(':').append(info);
        return packet.toString();
    }

    public static String tnc2(String source, String path, String info) {
        return tnc2(source, DESTINATION, path, info);
    }

    public static boolean isValidAddressee(String raw) {
        String value = normalizeCallsign(raw);
        return value.length() <= 9
                && value.matches("[A-Z0-9]{1,9}(?:-[A-Z0-9]{1,2})?");
    }

    public static boolean isValidMessageText(String text) {
        if (text == null || text.isEmpty() || text.length() > 67) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = Character.codePointAt(text, i);
            i += Character.charCount(cp);
            if (cp < 0x20 || cp > 0x7E || cp == '|' || cp == '~' || cp == '{') {
                return false;
            }
        }
        return true;
    }

    public static String messagePacket(String source, String destination, String path,
                                       String addressee, String message, String id) {
        String addr = normalizeCallsign(addressee);
        if (addr.length() > 9) {
            addr = addr.substring(0, 9);
        }
        StringBuilder padded = new StringBuilder(addr);
        while (padded.length() < 9) {
            padded.append(' ');
        }
        String body = message == null ? "" : message.replace('\r', ' ').replace('\n', ' ');
        if (body.length() > 67) {
            body = body.substring(0, 67);
        }
        String info = ":" + padded + ":" + body
                + (id == null || id.isEmpty() ? "" : "{" + id);
        return tnc2(source, destination, path, info);
    }

    public static String packet(String baseCall, String ssid, String destination, String path,
                                double lat, double lon, char table, char symbol,
                                double altMeters, String comment) {
        String info = positionInfo(lat, lon, table, symbol, altMeters, comment);
        return tnc2(source(baseCall, ssid), destination, path, info);
    }

    public static String packet(String baseCall, int ssid, String destination, String path,
                                double lat, double lon, char table, char symbol,
                                double altMeters, String comment) {
        return packet(baseCall, String.valueOf(ssid), destination, path, lat, lon,
                table, symbol, altMeters, comment);
    }

    public static String packet(String baseCall, String ssid, String destination, String path,
                                double lat, double lon, char table, char symbol,
                                double altMeters, String comment, boolean includeMotion,
                                int course, int speedKnots) {
        String info = positionInfo(lat, lon, table, symbol, altMeters, comment,
                includeMotion, course, speedKnots);
        return tnc2(source(baseCall, ssid), destination, path, info);
    }

    public static String packet(String baseCall, int ssid, String destination, String path,
                                double lat, double lon, char table, char symbol,
                                double altMeters, String comment, boolean includeMotion,
                                int course, int speedKnots) {
        return packet(baseCall, String.valueOf(ssid), destination, path, lat, lon,
                table, symbol, altMeters, comment, includeMotion, course, speedKnots);
    }

    public static String packet(String baseCall, String ssid, String path, double lat, double lon,
                                char table, char symbol, double altMeters, String comment) {
        return packet(baseCall, ssid, DESTINATION, path, lat, lon, table, symbol,
                altMeters, comment);
    }

    public static String packet(String baseCall, int ssid, String path, double lat, double lon,
                                char table, char symbol, double altMeters, String comment) {
        return packet(baseCall, String.valueOf(ssid), DESTINATION, path, lat, lon,
                table, symbol, altMeters, comment);
    }

    /** Uniform random point inside a circle of radiusMeters around the input. */
    public static double[] jitter(double lat, double lon, double radiusMeters) {
        double r = Math.max(1.0, radiusMeters);
        double distance = Math.sqrt(Math.random()) * r;
        double bearing = Math.random() * Math.PI * 2.0;
        double dLat = (distance * Math.cos(bearing)) / 111320.0;
        double cosLat = Math.cos(Math.toRadians(lat));
        if (Math.abs(cosLat) < 1e-6) {
            cosLat = 1e-6;
        }
        double dLon = (distance * Math.sin(bearing)) / (111320.0 * cosLat);
        double outLat = Math.max(-90.0, Math.min(90.0, lat + dLat));
        double outLon = lon + dLon;
        while (outLon > 180.0) {
            outLon -= 360.0;
        }
        while (outLon < -180.0) {
            outLon += 360.0;
        }
        return new double[]{outLat, outLon};
    }

    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = Math.toRadians(lat2 - lat1);
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static String formatCoords(double lat, double lon) {
        return String.format(Locale.US, "%.6f, %.6f", lat, lon);
    }

    private static final Pattern DMS_PATTERN = Pattern.compile(
            "^([+-]?\\d+(?:\\.\\d+)?)°(?:(\\d+(?:\\.\\d+)?)')?(?:(\\d+(?:\\.\\d+)?)\")?$");
    private static final Pattern DECIMAL_PATTERN = Pattern.compile(
            "^[+-]?\\d+(?:\\.\\d+)?$");

    /** Formats a coordinate as degrees/minutes/seconds with hemisphere. */
    public static String formatDms(double value, boolean longitude) {
        boolean negative = value < 0;
        double abs = Math.abs(value);
        long totalSeconds = Math.round(abs * 3600.0);
        int deg = (int) (totalSeconds / 3600);
        int rem = (int) (totalSeconds % 3600);
        int min = rem / 60;
        int sec = rem % 60;
        if (min >= 60) {
            deg += min / 60;
            min %= 60;
        }
        char direction = longitude
                ? (negative ? 'W' : 'E')
                : (negative ? 'S' : 'N');
        return deg + "°" + min + "'" + sec + "\" " + direction;
    }

    public static String formatLonDms(double lon) {
        return formatDms(lon, true);
    }

    public static String formatLatDms(double lat) {
        return formatDms(lat, false);
    }

    /** Parses the app's DMS format, and also tolerates decimal degrees. */
    public static Double parseDms(String raw, boolean longitude) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim().toUpperCase(Locale.US)
                .replace('º', '°')
                .replace('’', '\'')
                .replace('′', '\'')
                .replace('”', '"')
                .replace('″', '"')
                .replace(" ", "");
        if (s.isEmpty()) {
            return null;
        }
        char direction = 0;
        char last = s.charAt(s.length() - 1);
        if (last == 'N' || last == 'S' || last == 'E' || last == 'W') {
            direction = last;
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty()) {
            return null;
        }
        double degrees;
        if (s.indexOf('°') >= 0) {
            Matcher matcher = DMS_PATTERN.matcher(s);
            if (!matcher.matches()) {
                return null;
            }
            try {
                degrees = Double.parseDouble(matcher.group(1));
                double minutes = matcher.group(2) == null ? 0
                        : Double.parseDouble(matcher.group(2));
                double seconds = matcher.group(3) == null ? 0
                        : Double.parseDouble(matcher.group(3));
                if (minutes < 0 || minutes >= 60 || seconds < 0 || seconds >= 60) {
                    return null;
                }
                double abs = Math.abs(degrees) + minutes / 60.0 + seconds / 3600.0;
                return applyDirection(abs, direction, longitude);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (!DECIMAL_PATTERN.matcher(s).matches()) {
            return null;
        }
        try {
            degrees = Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
        if (direction != 0) {
            return applyDirection(Math.abs(degrees), direction, longitude);
        }
        double max = longitude ? 180.0 : 90.0;
        if (Math.abs(degrees) > max) {
            return null;
        }
        return degrees;
    }

    private static Double applyDirection(double abs, char direction, boolean longitude) {
        double max = longitude ? 180.0 : 90.0;
        if (Double.isNaN(abs) || Double.isInfinite(abs) || abs > max) {
            return null;
        }
        if (direction == 0) {
            return abs;
        }
        if (longitude) {
            if (direction != 'E' && direction != 'W') {
                return null;
            }
            return direction == 'W' ? -abs : abs;
        }
        if (direction != 'N' && direction != 'S') {
            return null;
        }
        return direction == 'S' ? -abs : abs;
    }

    /** Returns {lat, lon} or null. Input order is longitude, then latitude. */
    public static double[] parsePositionDms(String lonText, String latText) {
        Double lon = parseDms(lonText, true);
        Double lat = parseDms(latText, false);
        if (lon == null || lat == null) {
            return null;
        }
        return new double[]{lat, lon};
    }

    public static String formatPositionDms(double lat, double lon) {
        return formatLonDms(lon) + "  " + formatLatDms(lat);
    }

    /** Parse "lat, lon" or "lat lon"; tolerates full-width comma. */
    public static double[] parseCoords(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim().replace('，', ' ');
        if (s.isEmpty()) {
            return null;
        }
        s = s.replace(',', ' ').replace(';', ' ');
        String[] parts = s.split("\\s+");
        if (parts.length != 2) {
            return null;
        }
        try {
            double lat = Double.parseDouble(parts[0]);
            double lon = Double.parseDouble(parts[1]);
            if (Double.isNaN(lat) || Double.isNaN(lon)
                    || Double.isInfinite(lat) || Double.isInfinite(lon)) {
                return null;
            }
            if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
                return null;
            }
            return new double[]{lat, lon};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Double parseAltitude(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            double v = Double.parseDouble(raw.trim());
            if (Double.isNaN(v) || Double.isInfinite(v) || v < -500 || v > 30000) {
                return null;
            }
            return v;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
