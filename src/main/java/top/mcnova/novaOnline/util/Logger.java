package top.mcnova.novaOnline.util;

import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import static top.mcnova.novaOnline.util.Components.mm;

/**
 * 控制台日志输出，消息模板按 MiniMessage 解析，参数用 {@code {}} 占位符传入。
 */
public final class Logger {

    private static ComponentLogger logger;

    private Logger() {
    }

    public static void init(JavaPlugin plugin) {
        logger = plugin.getComponentLogger();
    }

    public static void debug(String message, Object... arguments) {
        if (MainConfigFile.Debug_Mode.getOrDefault()) {
            logger.info(mm(message), arguments);
        }
    }

    public static void info(String message, Object... arguments) {
        logger.info(mm(message), arguments);
    }

    public static void warn(String message, Object... arguments) {
        logger.warn(mm(message), arguments);
    }

    public static void error(String message, Object... arguments) {
        logger.error(mm(message), arguments);
    }
}
