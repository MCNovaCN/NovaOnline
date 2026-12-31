package top.mcnova.novaOnline.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.util.Logger;

public class PlayerJoinOrQuit implements Listener {

    private final Main plugin;
    private final PlayerDataManager playerDataManager;

    public PlayerJoinOrQuit(Main plugin) {
        this.plugin = plugin;
        this.playerDataManager = plugin.getPlayerDataManager();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        login(event.getPlayer());
    }

    public void login(Player player) {
        plugin.getPlayerNames().remember(player);
        String name = player.getName();
        playerDataManager.recordLogin(player)
                .thenRunAsync(() -> {
                    if (player.isOnline()) {
                        plugin.getPlaytimePermissionService().checkAndGrant(player);
                    }
                }, plugin.getServer().getScheduler().getMainThreadExecutor(plugin))
                .exceptionally(e -> {
                    Logger.error("记录玩家 {} 的登录状态失败", name, e);
                    return null;
                });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        String name = player.getName();
        plugin.getRewardReminderService().forget(player.getUniqueId());
        playerDataManager.recordLogout(player)
                .exceptionally(e -> {
                    Logger.error("记录玩家 {} 的退出时间失败", name, e);
                    return null;
                });
    }
}
