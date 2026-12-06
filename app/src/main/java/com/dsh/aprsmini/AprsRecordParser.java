package com.dsh.aprsmini;

import java.util.Locale;

/** Turns a received TNC2 packet into a record row. */
public final class AprsRecordParser {

    private AprsRecordParser() {
    }

    public static RecordEntry parse(String tnc2, String transport,
                                    String ownSource, boolean networkOnlyDirected) {
        return parse(tnc2, transport, ownSource, networkOnlyDirected, false);
    }

    public static RecordEntry parse(String tnc2, String transport,
                                    String ownSource, boolean networkOnlyDirected,
                                    boolean acceptOtherSsid) {
        Ax25Codec.Header header = Ax25Codec.parseTnc2(tnc2);
        if (header == null || header.info == null) {
            return null;
        }
        String from = header.source == null ? "" : header.source.trim().toUpperCase(Locale.US);
        String to = header.destination == null ? "" : header.destination.trim().toUpperCase(Locale.US);
        String info = header.info;
        String own = ownSource == null ? "" : ownSource.trim().toUpperCase(Locale.US);

        if (info.startsWith(":")) {
            if (info.length() < 11 || info.charAt(10) != ':') {
                return null;
            }
            String addressee = info.substring(1, 10).trim().toUpperCase(Locale.US);
            String message = info.substring(11);
            boolean exact = !own.isEmpty() && own.equals(addressee);
            boolean sameBase = acceptOtherSsid && !own.isEmpty()
                    && baseCall(own).equals(baseCall(addressee));
            if (networkOnlyDirected && !exact && !sameBase) {
                return null;
            }
            return new RecordEntry(System.currentTimeMillis(), transport,
                    exact || sameBase ? "定向消息" : "消息",
                    from, addressee, "", message, tnc2,
                    Double.NaN, Double.NaN, false);
        }
        if (networkOnlyDirected) {
            return null;
        }
        if (info.startsWith("!") || info.startsWith("=")
                || info.startsWith("@") || info.startsWith("/")) {
            double[] pos = parsePosition(info);
            if (pos != null) {
                String comment = positionComment(info);
                return new RecordEntry(System.currentTimeMillis(), transport, "位置",
                        from, to, comment, "", tnc2,
                        pos[0], pos[1], true);
            }
        }
        if (info.startsWith(">")) {
            return new RecordEntry(System.currentTimeMillis(), transport, "状态",
                    from, to, info.substring(1), "", tnc2,
                    Double.NaN, Double.NaN, false);
        }
        return new RecordEntry(System.currentTimeMillis(), transport, "其他",
                from, to, info, "", tnc2,
                Double.NaN, Double.NaN, false);
    }

    private static String baseCall(String value) {
        if (value == null) {
            return "";
        }
        int dash = value.indexOf('-');
        return (dash >= 0 ? value.substring(0, dash) : value).trim().toUpperCase(Locale.US);
    }

    private static double[] parsePosition(String info) {
        int start = 1;
        if (info.charAt(0) == '@' || info.charAt(0) == '/') {
            start += 7;
        }
        if (start + 19 > info.length()) {
            return null;
        }
        String latText = info.substring(start, start + 8);
        char table = info.charAt(start + 8);
        String lonText = info.substring(start + 9, start + 18);
        if (table != '/' && table != '\\') {
            return null;
        }
        try {
            char latHemi = latText.charAt(7);
            char lonHemi = lonText.charAt(8);
            if ((latHemi != 'N' && latHemi != 'S')
                    || (lonHemi != 'E' && lonHemi != 'W')) {
                return null;
            }
            double latDeg = Double.parseDouble(latText.substring(0, 2));
            double latMin = Double.parseDouble(latText.substring(2, 7));
            double lonDeg = Double.parseDouble(lonText.substring(0, 3));
            double lonMin = Double.parseDouble(lonText.substring(3, 8));
            double lat = latDeg + latMin / 60.0;
            double lon = lonDeg + lonMin / 60.0;
            if (latHemi == 'S') {
                lat = -lat;
            }
            if (lonHemi == 'W') {
                lon = -lon;
            }
            if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
                return null;
            }
            return new double[]{lat, lon};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String positionComment(String info) {
        int start = 1;
        if (info.charAt(0) == '@' || info.charAt(0) == '/') {
            start += 7;
        }
        int commentAt = start + 19;
        if (commentAt >= info.length()) {
            return "";
        }
        return info.substring(commentAt).trim();
    }
}
