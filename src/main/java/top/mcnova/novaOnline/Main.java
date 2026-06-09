package top.mcnova.novaOnline;

import org.bukkit.Bukkit;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.api.http.PlaytimeApi;
import top.mcnova.novaOnline.command.CommandManager;
import top.mcnova.novaOnline.listener.PlayerDeath;
import top.mcnova.novaOnline.listener.PlayerJoinOrQuit;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.manager.PlaytimePermissionService;
import top.mcnova.novaOnline.storage.ConfigManager;
import top.mcnova.novaOnline.storage.DatabaseManager;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.util.Logger;
import top.mcnova.novaOnline.util.ToastUtil;

public final class Main extends JavaPlugin {

    private ConfigManager configManager;
    private DatabaseManager databaseManager;
    private PlayerDataManager playerDataManager;
    private PlaytimePermissionService playtimePermissionService;

    private PlaytimeApi playtimeApi;
    private static ToastUtil toastUtil;

    @Override
    public void onEnable() {
        // Plugin startup logic
        Logger.init(this);

        configManager = new ConfigManager(this);

        databaseManager = new DatabaseManager(this);
        if (!databaseManager.isAvailable()) {
            getComponentLogger().error(Messages.DatabaseConnectFailed.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        playerDataManager = new PlayerDataManager(this);

        playtimePermissionService = new PlaytimePermissionService(this);

        registerListeners(new PlayerJoinOrQuit(this), new PlayerDeath(this));

        new CommandManager(this);

        toastUtil = new ToastUtil(this);

        playtimeApi = new PlaytimeApi(this);

        playtimePermissionService.start();

        getComponentLogger().info(Messages.PluginEnable.getMessage());
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        // 记录所有在线玩家的退出时间
        if (playerDataManager != null) {
            Bukkit.getOnlinePlayers().forEach(player -> playerDataManager.recordLogout(player));
        }

        if (playtimePermissionService != null) {
            playtimePermissionService.stop();
        }

        if (playtimeApi != null) {
            playtimeApi.stop();
        }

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

    public PlaytimePermissionService getPlaytimePermissionService() {
        return playtimePermissionService;
    }
}
