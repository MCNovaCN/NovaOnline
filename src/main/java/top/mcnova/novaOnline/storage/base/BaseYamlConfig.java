package top.mcnova.novaOnline.storage.base;


import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;


public class BaseYamlConfig implements IBaseYamlConfig {
    public FileConfiguration config;
    private final File yamlFile;
    private final JavaPlugin plugin;

    public BaseYamlConfig(JavaPlugin plugin, String name) {
        this.plugin = plugin;
        String fileName = name + ".yml";
        yamlFile = new File(plugin.getDataFolder(), fileName);
        if (!yamlFile.exists()) {
            plugin.saveResource(fileName, false);
        }
    }

    @Override
    public void load() {
        reload();
    }

    @Override
    public void reload() {
        config = YamlConfiguration.loadConfiguration(yamlFile);
    }

    @Override
    public void save() {
        try {
            config.save(yamlFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
        reload();
    }

    public JavaPlugin getPlugin() {
        return plugin;
    }
}
