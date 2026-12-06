package com.dsh.aprsmini;

import java.util.Locale;

/** Parses the deliberately small interval language used by the timer page. */
public final class TimeInterval {

    public static final long MIN_SECONDS = 10;
    public static final long MAX_SECONDS = 86400;

    private TimeInterval() {
    }

    public static long parseSeconds(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("发送间隔不能为空");
        }
        String s = raw.trim().toLowerCase(Locale.US);
        if (s.isEmpty()) {
            throw new IllegalArgumentException("发送间隔不能为空");
        }
        double multiplier;
        String number;
        char last = s.charAt(s.length() - 1);
        if (last == 's' || last == 'm' || last == 'h') {
            multiplier = last == 's' ? 1 : (last == 'm' ? 60 : 3600);
            number = s.substring(0, s.length() - 1).trim();
        } else {
            multiplier = 1;
            number = s;
        }
        if (number.isEmpty()) {
            throw new IllegalArgumentException("发送间隔缺少数值");
        }
        if (!number.matches("\\d+(\\.\\d+)?")) {
            throw new IllegalArgumentException("只支持数字加 s/m/h");
        }
        double value;
        try {
            value = Double.parseDouble(number);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("发送间隔格式不正确");
        }
        double seconds = value * multiplier;
        if (seconds < MIN_SECONDS) {
            throw new IllegalArgumentException("发送间隔不能少于 10 秒");
        }
        if (seconds > MAX_SECONDS) {
            throw new IllegalArgumentException("发送间隔不能超过 24 小时");
        }
        return Math.round(seconds);
    }

    public static String describe(long seconds) {
        if (seconds % 3600 == 0) {
            return (seconds / 3600) + " 小时";
        }
        if (seconds % 60 == 0) {
            return (seconds / 60) + " 分钟";
        }
        return seconds + " 秒";
    }
}
