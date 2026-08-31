package top.mcnova.novaOnline.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.util.Logger;

import java.util.concurrent.CompletableFuture;

public class PlayerJoinOrQuit implements Listener {

    private final Main plugin;
    private final PlayerDataManager playerDataManager;

    public PlayerJoinOrQuit(Main plugin) {
        this.plugin = plugin;
        this.playerDataManager = plugin.getPlayerDataManager();
    }

    /**
     * 先补齐上次异常退出遗留的空 quit_time，再开一条新会话，最后刷新缓存并检查在线时长权限。
     * 每一步都要确认玩家还在线，否则闪退的玩家会留下一条永不关闭的会话。
     */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        playerDataManager.updatePlayerIp(player);

        playerDataManager.recordLogout(player.getUniqueId())
                .thenCompose(ignored -> player.isOnline()
                        ? playerDataManager.recordLogin(player)
                        : CompletableFuture.completedFuture(null))
                .thenCompose(ignored -> player.isOnline()
                        ? playerDataManager.refreshTotalPlayTimeCache(player)
                        : CompletableFuture.completedFuture(0L))
                .thenRun(() -> {
                    if (player.isOnline()) {
                        plugin.getPlaytimePermissionService().checkAndGrant(player);
                    }
                })
                .exceptionally(e -> {
                    Logger.error("记录玩家 {} 的登录状态失败", player.getName(), e);
                    return null;
                });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        plugin.getRewardReminderService().forget(player.getUniqueId());
        playerDataManager.recordLogout(player)
                .exceptionally(e -> {
                    Logger.error("记录玩家 {} 的退出时间失败", player.getName(), e);
                    return null;
                });
    }
}
