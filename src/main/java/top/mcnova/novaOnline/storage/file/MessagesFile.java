package top.mcnova.novaOnline.storage.file;

import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.base.BaseYamlConfig;

public class MessagesFile extends BaseYamlConfig {
    public MessagesFile(JavaPlugin plugin) {
        super(plugin, "messages");
    }

    @Override
    public void load() {
        super.load();

        //加载消息
        loadMessages();
    }

    private void loadMessages() {
        // 生成默认的消息
        String defaultPrefix = "<gray>[<gold>Nova<aqua>Online<gray>]";
        config.addDefault("prefix", defaultPrefix);
        for (Messages message : Messages.values()) {
            config.addDefault(message.getPath(), message.getRawMessage());
        }
        config.options().copyDefaults(true);
        save();

        for (Messages message : Messages.values()) {
            String prefix = config.getString("prefix");
            String configPath = message.getPath();
            if (configPath == null) {
                getPlugin().getLogger().severe("无法获取消息 " + message + " 请尝试删除配置文件后重启重新生成");
                continue;
            }
            String string = config.getString(configPath);
            if (string == null) {
                getPlugin().getLogger().severe("无法获取消息 " + message.getPath() + " 请尝试删除配置文件后重启重新生成");
                continue;
            }
            message.setMessage(string.replace("%prefix%", prefix == null ? defaultPrefix : prefix));
        }
    }
}
