package top.mcnova.novaOnline.storage.base;

import org.bukkit.configuration.InvalidConfigurationException;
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

    private final File file;

    protected FileConfiguration config;

    protected BaseYamlConfig(JavaPlugin plugin, String name) {
        this(new File(plugin.getDataFolder(), name + ".yml"));
        String fileName = name + ".yml";
        if (!file.exists()) {
            plugin.saveResource(fileName, false);
        }
    }

    protected BaseYamlConfig(File file) {
        this.file = file;
    }

    public void load() {
        // loadConfiguration 在语法错误时会返回空配置，随后保存默认值会覆盖原文件。
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException("读取配置文件失败：" + file, e);
        }
        config = loaded;
    }

    public void save() {
        try {
            config.save(file);
        } catch (IOException e) {
            Logger.error("保存配置文件 {} 失败", file.getName(), e);
        }
    }
}
