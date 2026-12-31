package top.mcnova.novaOnline.util;

import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 在线时长的解析与展示。
 */
public final class Durations {

    private static final Pattern DURATION = Pattern.compile("^(\\d+)\\s*([a-zA-Z]*)$");

    private Durations() {
    }

    /**
     * 解析配置中的时长文本，支持 {@code 10s} / {@code 5m} / {@code 2h} / {@code 1d} 与纯数字（秒）。
     *
     * @throws IllegalArgumentException 格式错误或超出可表示的秒数
     */
    public static long parseSeconds(String text) {
        Matcher matcher = DURATION.matcher(text == null ? "" : text.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("无效时长：" + text);
        }

        long amount = Long.parseLong(matcher.group(1));
        String unit = matcher.group(2).toLowerCase(Locale.ROOT);
        long multiplier = switch (unit) {
            case "", "s" -> 1L;
            case "m" -> 60L;
            case "h" -> 3600L;
            case "d" -> 86400L;
            default -> throw new IllegalArgumentException("无效时长单位：" + unit);
        };
        try {
            return Math.multiplyExact(amount, multiplier);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("时长过大：" + text, e);
        }
    }

    /**
     * 将秒数格式化为中文可读时长，不足一天时省略天数。
     */
    public static String format(long seconds) {
        long days = TimeUnit.SECONDS.toDays(seconds);
        long hours = TimeUnit.SECONDS.toHours(seconds) % 24;
        long minutes = TimeUnit.SECONDS.toMinutes(seconds) % 60;
        long secs = seconds % 60;

        if (days > 0) {
            return "%d天 %d小时 %d分钟 %d秒".formatted(days, hours, minutes, secs);
        }
        return "%d小时 %d分钟 %d秒".formatted(hours, minutes, secs);
    }
}
