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
     * @return 对应的秒数，无法解析时返回 0
     */
    public static long parseSeconds(String text) {
        if (text == null || text.isBlank()) {
            return 0L;
        }
        Matcher matcher = DURATION.matcher(text.trim());
        if (!matcher.matches()) {
            Logger.warn("无法解析时长 {}，已按 0 秒处理", text);
            return 0L;
        }

        long amount = Long.parseLong(matcher.group(1));
        String unit = matcher.group(2).toLowerCase(Locale.ROOT);
        return switch (unit) {
            case "", "s" -> amount;
            case "m" -> amount * 60L;
            case "h" -> amount * 3600L;
            case "d" -> amount * 86400L;
            default -> {
                Logger.warn("无法识别的时长单位 {}，已按秒处理", unit);
                yield amount;
            }
        };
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
