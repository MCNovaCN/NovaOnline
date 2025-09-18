package top.mcnova.novaOnline.util;

import net.kyori.adventure.text.Component;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import static top.mcnova.novaOnline.util.Components.mm;

public class Logger {
    private static JavaPlugin plugin = null;

    public static void init(JavaPlugin plugin) {
        Logger.plugin = plugin;
    }

    /**
     * 输出调试信息<br>
     * 只有开启了Debug模式才会输出
     *
     * @param message   调试消息组件
     * @param arguments 消息的参数
     */
    public static void debug(Component message, Object... arguments) {
        if (MainConfigFile.Debug_Mode.getOrDefault()) {
            plugin.getComponentLogger().info(message, arguments);
        }
    }

    /**
     * 输出调试信息<br>
     * 只有开启了Debug模式才会输出
     *
     * @param message   调试消息
     * @param arguments 消息的参数
     */
    public static void debug(String message, Object... arguments) {
        debug(mm(message), arguments);
    }


    /**
     * 输出普通信息
     *
     * @param message   普通消息组件
     * @param arguments 消息的参数
     */
    public static void info(Component message, Object... arguments) {
        plugin.getComponentLogger().info(message, arguments);
    }

    /**
     * 输出普通信息
     *
     * @param message   普通消息
     * @param arguments 消息的参数
     */
    public static void info(String message, Object... arguments) {
        info(mm(message), arguments);
    }

    /**
     * 输出警告信息
     *
     * @param message   警告消息组件
     * @param arguments 消息的参数
     */
    public static void warn(Component message, Object... arguments) {
        plugin.getComponentLogger().warn(message, arguments);
    }

    /**
     * 输出警告信息
     *
     * @param message   警告消息
     * @param arguments 消息的参数
     */
    public static void warn(String message, Object... arguments) {
        warn(mm(message), arguments);
    }

    /**
     * 输出错误信息
     *
     * @param message   错误消息组件
     * @param arguments 消息的参数
     */
    public static void error(Component message, Object... arguments) {
        plugin.getComponentLogger().error(message, arguments);
    }

    /**
     * 输出错误信息
     *
     * @param message   错误消息
     * @param arguments 消息的参数
     */
    public static void error(String message, Object... arguments) {
        error(mm(message), arguments);
    }

}
