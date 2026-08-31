package top.mcnova.novaOnline.storage.base;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.util.Logger;

import java.io.File;
import java.io.IOException;

/**
 * 基于 Bukkit YamlConfiguration 的配置文件，首次加载时从 jar 内释放默认文件。
 */
public abstract class BaseYamlConfig {

    private final JavaPlugin plugin;
    private final File file;

    protected FileConfiguration config;

    protected BaseYamlConfig(JavaPlugin plugin, String name) {
        this.plugin = plugin;
        String fileName = name + ".yml";
        this.file = new File(plugin.getDataFolder(), fileName);
        if (!file.exists()) {
            plugin.saveResource(fileName, false);
        }
    }

    public void load() {
        config = YamlConfiguration.loadConfiguration(file);
    }

    public void save() {
        try {
            config.save(file);
        } catch (IOException e) {
            Logger.error("保存配置文件 {} 失败", file.getName(), e);
            return;
        }
        load();
    }

    protected JavaPlugin getPlugin() {
        return plugin;
    }
}
