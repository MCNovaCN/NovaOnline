package top.mcnova.novaOnline.storage.file;

import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.base.BaseYamlConfig;
import top.mcnova.novaOnline.util.Logger;

import java.io.File;

public class MessagesFile extends BaseYamlConfig {

    private static final String DEFAULT_PREFIX = "<gray>[<gold>Nova<aqua>Online<gray>]";

    public MessagesFile(JavaPlugin plugin) {
        super(plugin, "messages");
    }

    MessagesFile(File file) {
        super(file);
    }

    @Override
    public void load() {
        super.load();

        boolean changed = !config.contains("prefix");
        config.addDefault("prefix", DEFAULT_PREFIX);
        for (Messages message : Messages.values()) {
            changed |= !config.contains(message.getPath());
            config.addDefault(message.getPath(), message.getDefaultMessage());
        }
        config.options().copyDefaults(true);
        if (changed) {
            save();
        }

        String prefix = config.getString("prefix", DEFAULT_PREFIX);
        for (Messages message : Messages.values()) {
            String text = config.getString(message.getPath());
            if (text == null) {
                Logger.error("无法读取消息 {}，请删除 messages.yml 后重启以重新生成", message.getPath());
                continue;
            }
            message.setMessage(text.replace("%prefix%", prefix));
        }
    }
}
