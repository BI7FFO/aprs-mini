package com.dsh.aprsmini;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** AX.25 UI frame encoding/decoding for the APRS AFSK path. */
public final class Ax25Codec {

    private Ax25Codec() {
    }

    public static final class Header {
        public String source;
        public String destination;
        public String path;
        public String info;
    }

    public static Header parseTnc2(String packet) {
        if (packet == null) {
            return null;
        }
        String p = packet.trim();
        int colon = p.indexOf(':');
        int gt = p.indexOf('>');
        if (colon <= 0 || gt <= 0 || gt > colon) {
            return null;
        }
        Header h = new Header();
        h.source = p.substring(0, gt).trim().toUpperCase(Locale.US);
        String rest = p.substring(gt + 1, colon);
        int comma = rest.indexOf(',');
        if (comma < 0) {
            h.destination = rest.trim().toUpperCase(Locale.US);
            h.path = "";
        } else {
            h.destination = rest.substring(0, comma).trim().toUpperCase(Locale.US);
            h.path = rest.substring(comma + 1).trim();
        }
        h.info = p.substring(colon + 1);
        return h;
    }

    public static byte[] encode(String tnc2) {
        Header h = parseTnc2(tnc2);
        if (h == null) {
            return null;
        }
        Call dest = Call.parse(h.destination);
        Call src = Call.parse(h.source);
        if (dest == null || src == null) {
            return null;
        }
        List<Call> path = new ArrayList<>();
        if (h.path != null && !h.path.trim().isEmpty()) {
            for (String segment : h.path.split(",")) {
                String s = segment.trim();
                if (s.isEmpty()) {
                    continue;
                }
                if (s.endsWith("*")) {
                    s = s.substring(0, s.length() - 1);
                }
                if (isNetworkOnlyPath(s)) {
                    continue;
                }
                Call call = Call.parse(s);
                if (call != null && path.size() < 8) {
                    path.add(call);
                }
            }
        }
        List<Byte> frame = new ArrayList<>();
        addAddress(frame, dest, false);
        addAddress(frame, src, path.isEmpty());
        for (int i = 0; i < path.size(); i++) {
            addAddress(frame, path.get(i), i == path.size() - 1);
        }
        frame.add((byte) 0x03);
        frame.add((byte) 0xF0);
        byte[] info = (h.info == null ? "" : h.info).getBytes(StandardCharsets.UTF_8);
        for (byte b : info) {
            frame.add(b);
        }
        byte[] withoutFcs = toBytes(frame);
        int fcs = crc16(withoutFcs, withoutFcs.length) ^ 0xFFFF;
        frame.add((byte) (fcs & 0xFF));
        frame.add((byte) ((fcs >>> 8) & 0xFF));
        return toBytes(frame);
    }

    public static String decode(byte[] frame) {
        if (frame == null || frame.length < 17) {
            return null;
        }
        int crc = crc16(frame, frame.length);
        if (crc != 0xF0B8) {
            return null;
        }
        int pos = 0;
        Call dest = readAddress(frame, pos);
        if (dest == null) {
            return null;
        }
        pos += 7;
        Call src = readAddress(frame, pos);
        if (src == null) {
            return null;
        }
        pos += 7;
        Call source = src;
        boolean last = src.last;
        List<String> path = new ArrayList<>();
        while (!last && pos + 7 <= frame.length) {
            Call digi = readAddress(frame, pos);
            if (digi == null) {
                return null;
            }
            pos += 7;
            last = digi.last;
            String label = digi.text();
            if (digi.used) {
                label += "*";
            }
            path.add(label);
            if (path.size() >= 8) {
                break;
            }
        }
        if (pos + 2 > frame.length) {
            return null;
        }
        int control = frame[pos++] & 0xFF;
        if (control != 0x03) {
            return null;
        }
        int pid = frame[pos++] & 0xFF;
        if (pid != 0xF0) {
            return null;
        }
        int infoLen = frame.length - 2 - pos;
        if (infoLen < 0) {
            return null;
        }
        String info = new String(frame, pos, infoLen, StandardCharsets.UTF_8);
        StringBuilder tnc2 = new StringBuilder();
        tnc2.append(source.text()).append('>').append(dest.text());
        if (!path.isEmpty()) {
            tnc2.append(',').append(String.join(",", path));
        }
        tnc2.append(':').append(info);
        return tnc2.toString();
    }

    /** Remove APRS-IS-only path elements before sending over audio. */
    public static String audioPath(String path) {
        if (path == null || path.trim().isEmpty()) {
            return "";
        }
        List<String> out = new ArrayList<>();
        for (String segment : path.split(",")) {
            String s = segment.trim();
            if (s.isEmpty() || isNetworkOnlyPath(s.endsWith("*")
                    ? s.substring(0, s.length() - 1) : s)) {
                continue;
            }
            out.add(s);
        }
        return String.join(",", out);
    }

    private static boolean isNetworkOnlyPath(String s) {
        if (s == null) {
            return true;
        }
        String u = s.toUpperCase(Locale.US);
        return u.equals("TCPIP") || u.equals("TCPIP*")
                || u.equals("TCPXX") || u.equals("TCPXX*")
                || u.startsWith("Q") && u.length() == 3
                && Character.isLetter(u.charAt(1));
    }

    private static void addAddress(List<Byte> out, Call call, boolean last) {
        String value = call.call;
        for (int i = 0; i < 6; i++) {
            char c = i < value.length() ? value.charAt(i) : ' ';
            out.add((byte) (c << 1));
        }
        int ssid = (call.ssid & 0x0F) << 1;
        ssid |= 0x60;
        if (last) {
            ssid |= 0x01;
        }
        out.add((byte) ssid);
    }

    private static Call readAddress(byte[] frame, int start) {
        if (start + 7 > frame.length) {
            return null;
        }
        StringBuilder call = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            char c = (char) ((frame[start + i] & 0xFF) >>> 1);
            if (c != ' ') {
                call.append(c);
            }
        }
        int ssidByte = frame[start + 6] & 0xFF;
        Call out = new Call();
        out.call = call.toString().trim().toUpperCase(Locale.US);
        out.ssid = (ssidByte >>> 1) & 0x0F;
        out.last = (ssidByte & 0x01) != 0;
        out.used = (ssidByte & 0x80) != 0;
        if (out.call.isEmpty()) {
            return null;
        }
        return out;
    }

    static int crc16(byte[] data, int len) {
        int crc = 0xFFFF;
        for (int i = 0; i < len; i++) {
            crc ^= data[i] & 0xFF;
            for (int j = 0; j < 8; j++) {
                if ((crc & 1) != 0) {
                    crc = (crc >>> 1) ^ 0x8408;
                } else {
                    crc >>>= 1;
                }
            }
        }
        return crc & 0xFFFF;
    }

    private static byte[] toBytes(List<Byte> list) {
        byte[] out = new byte[list.size()];
        for (int i = 0; i < list.size(); i++) {
            out[i] = list.get(i);
        }
        return out;
    }

    private static final class Call {
        String call;
        int ssid;
        boolean last;
        boolean used;

        static Call parse(String raw) {
            if (raw == null) {
                return null;
            }
            String value = raw.trim().toUpperCase(Locale.US);
            int dash = value.indexOf('-');
            String base = dash >= 0 ? value.substring(0, dash) : value;
            if (base.isEmpty() || base.length() > 6
                    || !base.matches("[A-Z0-9]+")) {
                return null;
            }
            Call call = new Call();
            call.call = base;
            call.ssid = 0;
            if (dash >= 0) {
                try {
                    call.ssid = Integer.parseInt(value.substring(dash + 1));
                } catch (NumberFormatException e) {
                    return null;
                }
                if (call.ssid < 0 || call.ssid > 15) {
                    return null;
                }
            }
            return call;
        }

        String text() {
            return ssid == 0 ? call : call + "-" + ssid;
        }
    }
}
