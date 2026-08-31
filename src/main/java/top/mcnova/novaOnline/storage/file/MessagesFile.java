package top.mcnova.novaOnline.storage.file;

import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.base.BaseYamlConfig;
import top.mcnova.novaOnline.util.Logger;

public class MessagesFile extends BaseYamlConfig {

    private static final String DEFAULT_PREFIX = "<gray>[<gold>Nova<aqua>Online<gray>]";

    public MessagesFile(JavaPlugin plugin) {
        super(plugin, "messages");
    }

    @Override
    public void load() {
        super.load();

        config.addDefault("prefix", DEFAULT_PREFIX);
        for (Messages message : Messages.values()) {
            config.addDefault(message.getPath(), message.getRawMessage());
        }
        config.options().copyDefaults(true);
        save();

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
