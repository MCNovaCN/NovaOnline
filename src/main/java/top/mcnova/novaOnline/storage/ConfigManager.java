package top.mcnova.novaOnline.storage;

import cc.carm.lib.configuration.source.ConfigurationHolder;
import cc.carm.lib.mineconfiguration.bukkit.MineConfiguration;
import cc.carm.lib.mineconfiguration.bukkit.source.BukkitSource;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.storage.file.MessagesFile;
import top.mcnova.novaOnline.storage.file.PlaytimePermissionsFile;
import top.mcnova.novaOnline.storage.file.RewardsFile;

public class ConfigManager {
    private final Main plugin;
    private final ConfigurationHolder<BukkitSource> configFileHolder;
    private final MessagesFile messagesFile;
    private final RewardsFile rewardsFile;
    private final PlaytimePermissionsFile playtimePermissionsFile;

    public ConfigManager(Main plugin) {
        this.plugin = plugin;

        configFileHolder = MineConfiguration.from(plugin, "config.yml");
        messagesFile = new MessagesFile(plugin);
        rewardsFile = new RewardsFile(plugin);
        playtimePermissionsFile = new PlaytimePermissionsFile(plugin);

        loadConfigurations();
    }

    public RewardsFile getRewardsFile() {
        return rewardsFile;
    }

    public PlaytimePermissionsFile getPlaytimePermissionsFile() {
        return playtimePermissionsFile;
    }

    public void loadConfigurations() {
        configFileHolder.initialize(MainConfigFile.class);
        messagesFile.load();
        rewardsFile.load();
        playtimePermissionsFile.load();
    }

    public void reloadConfigurations() {
        try {
            configFileHolder.reload();
            messagesFile.load();
            rewardsFile.load();
            playtimePermissionsFile.load();
        } catch (Exception e) {
            handleFileException(e, "重载配置文件失败");
        }
    }

    public void saveConfigurations() {
        try {
            configFileHolder.save();
            messagesFile.save();
            rewardsFile.save();
            playtimePermissionsFile.save();
        } catch (Exception e) {
            handleFileException(e, "保存配置文件失败");
        }
    }

    private void handleFileException(Exception e, String message) {
        plugin.getLogger().severe(message + ": " + e.getMessage());
        if (MainConfigFile.Debug_Mode.getOrDefault()) {
            e.printStackTrace();
        }
    }

}
