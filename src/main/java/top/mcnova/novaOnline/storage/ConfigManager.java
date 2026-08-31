package top.mcnova.novaOnline.storage;

import cc.carm.lib.configuration.source.ConfigurationHolder;
import cc.carm.lib.mineconfiguration.bukkit.MineConfiguration;
import cc.carm.lib.mineconfiguration.bukkit.source.BukkitSource;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.storage.file.MessagesFile;
import top.mcnova.novaOnline.storage.file.PlaytimePermissionsFile;
import top.mcnova.novaOnline.storage.file.RewardsFile;
import top.mcnova.novaOnline.util.Logger;

public class ConfigManager {

    private final ConfigurationHolder<BukkitSource> mainConfig;
    private final MessagesFile messagesFile;
    private final RewardsFile rewardsFile;
    private final PlaytimePermissionsFile playtimePermissionsFile;

    public ConfigManager(Main plugin) {
        mainConfig = MineConfiguration.from(plugin, "config.yml");
        messagesFile = new MessagesFile(plugin);
        rewardsFile = new RewardsFile(plugin);
        playtimePermissionsFile = new PlaytimePermissionsFile(plugin);

        mainConfig.initialize(MainConfigFile.class);
        loadFiles();
    }

    public RewardsFile getRewardsFile() {
        return rewardsFile;
    }

    public PlaytimePermissionsFile getPlaytimePermissionsFile() {
        return playtimePermissionsFile;
    }

    public void reload() {
        try {
            mainConfig.reload();
        } catch (Exception e) {
            Logger.error("重载 config.yml 失败", e);
        }
        loadFiles();
    }

    private void loadFiles() {
        messagesFile.load();
        rewardsFile.load();
        playtimePermissionsFile.load();
    }
}
