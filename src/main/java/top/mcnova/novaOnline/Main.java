package top.mcnova.novaOnline;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.api.http.PlaytimeApi;
import top.mcnova.novaOnline.command.CommandManager;
import top.mcnova.novaOnline.command.OnlineTimeCommand;
import top.mcnova.novaOnline.command.RewerdMenuCommand;
import top.mcnova.novaOnline.listener.PlayerCommand;
import top.mcnova.novaOnline.listener.PlayerDeath;
import top.mcnova.novaOnline.listener.PlayerJoinOrQuit;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.ConfigManager;
import top.mcnova.novaOnline.storage.DatabaseManager;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.util.Logger;
import top.mcnova.novaOnline.util.ToastUtil;

public final class Main extends JavaPlugin {

    private ConfigManager configManager;
    private DatabaseManager databaseManager;
    private PlayerDataManager playerDataManager;

    private PlaytimeApi playtimeApi;
    private static ToastUtil toastUtil;

    @Override
    public void onEnable() {
        // Plugin startup logic
        Logger.init(this);

        configManager = new ConfigManager(this);

        databaseManager = new DatabaseManager(this);

        playerDataManager = new PlayerDataManager(this);

        registerListeners(new PlayerJoinOrQuit(this), new PlayerDeath(this), new PlayerCommand(this));

        new CommandManager(this);

        toastUtil = new ToastUtil(this);

        playtimeApi = new PlaytimeApi(this);

        getComponentLogger().info(Messages.PluginEnable.getMessage());
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        // 记录所有在线玩家的退出时间
        Bukkit.getOnlinePlayers().forEach(player -> playerDataManager.recordLogout(player));

        getPlaytimeApi().stop();

        getComponentLogger().info(Messages.PluginDisable.getMessage());
    }

    private void registerListeners(Listener... listeners) {
        for (Listener listener : listeners) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public static ToastUtil getToastUtil() {
        return toastUtil;
    }

    public PlaytimeApi getPlaytimeApi() {
        return playtimeApi;
    }
}
