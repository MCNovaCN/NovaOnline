package top.mcnova.novaOnline;

import org.bukkit.Bukkit;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.api.http.PlaytimeApi;
import top.mcnova.novaOnline.command.CommandManager;
import top.mcnova.novaOnline.listener.NewYearCountdown;
import top.mcnova.novaOnline.listener.PlayerDeath;
import top.mcnova.novaOnline.listener.PlayerJoinOrQuit;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.manager.PlayerNames;
import top.mcnova.novaOnline.manager.PlaytimePermissionService;
import top.mcnova.novaOnline.manager.RewardClaimService;
import top.mcnova.novaOnline.manager.RewardReminderService;
import top.mcnova.novaOnline.storage.ConfigManager;
import top.mcnova.novaOnline.storage.DatabaseManager;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.util.Logger;
import top.mcnova.novaOnline.util.ToastUtil;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class Main extends JavaPlugin {

    private static final long SHUTDOWN_FLUSH_SECONDS = 5L;

    private ConfigManager configManager;
    private final PlayerNames playerNames = new PlayerNames();
    private DatabaseManager databaseManager;
    private PlayerDataManager playerDataManager;
    private PlaytimePermissionService playtimePermissionService;
    private RewardReminderService rewardReminderService;
    private RewardClaimService rewardClaimService;
    private PlaytimeApi playtimeApi;
    private NewYearCountdown countdown;
    private ToastUtil toastUtil;

    @Override
    public void onEnable() {
        Logger.init(this);
        toastUtil = new ToastUtil(this);
        configManager = new ConfigManager(this);

        databaseManager = new DatabaseManager(this);
        if (!databaseManager.isAvailable()) {
            getComponentLogger().error(Messages.DatabaseConnectFailed.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        playerDataManager = new PlayerDataManager(this);
        rewardClaimService = new RewardClaimService(this);
        playtimePermissionService = new PlaytimePermissionService(this);
        rewardReminderService = new RewardReminderService(this);
        playtimeApi = new PlaytimeApi(this);

        PlayerJoinOrQuit sessions = new PlayerJoinOrQuit(this);
        countdown = new NewYearCountdown(this);
        registerListeners(sessions, new PlayerDeath(this), countdown);
        new CommandManager(this);

        Bukkit.getOnlinePlayers().forEach(sessions::login);
        Bukkit.getScheduler().runTaskTimer(this, playerDataManager::heartbeat, 600L, 600L);
        playtimePermissionService.start();
        rewardReminderService.start();
        countdown.reload();
        getComponentLogger().info(Messages.PluginEnable.getMessage());
    }

    @Override
    public void onDisable() {
        if (countdown != null) {
            countdown.stop();
        }
        if (playtimePermissionService != null) {
            playtimePermissionService.stop();
        }
        if (rewardReminderService != null) {
            rewardReminderService.stop();
        }
        if (playerDataManager != null) {
            flushLogouts();
        }
        if (playtimeApi != null) {
            playtimeApi.stop();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        getComponentLogger().info(Messages.PluginDisable.getMessage());
    }

    /**
     * 关服时连接池会立刻销毁，所以必须等退出时间写完再关闭数据库，否则这段在线时长会丢失。
     */
    private void flushLogouts() {
        try {
            CompletableFuture.allOf(playerDataManager.closeAllSessions(), rewardClaimService.stop())
                    .get(SHUTDOWN_FLUSH_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            getComponentLogger().warn("关服时未能完成所有退出或奖励记录写入", e);
        }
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

    public PlayerNames getPlayerNames() {
        return playerNames;
    }

    public PlaytimePermissionService getPlaytimePermissionService() {
        return playtimePermissionService;
    }

    public RewardReminderService getRewardReminderService() {
        return rewardReminderService;
    }

    public RewardClaimService getRewardClaimService() {
        return rewardClaimService;
    }

    public PlaytimeApi getPlaytimeApi() {
        return playtimeApi;
    }

    public NewYearCountdown getCountdown() {
        return countdown;
    }

    public ToastUtil getToastUtil() {
        return toastUtil;
    }
}
