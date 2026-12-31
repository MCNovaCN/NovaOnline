package top.mcnova.novaOnline.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.util.UUID;

/**
 * 在线时长超过阈值的老玩家死亡时改为掉落背包。
 */
public class PlayerDeath implements Listener {

    private final PlayerDataManager playerDataManager;

    public PlayerDeath(Main plugin) {
        this.playerDataManager = plugin.getPlayerDataManager();
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!MainConfigFile.Enable_Death_Drop.getOrDefault()) {
            return;
        }

        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (!playerDataManager.isTotalPlayTimeCached(uuid)) {
            // 缓存是异步加载的，缺失时保持原有掉落规则，顺便补一次缓存
            Logger.debug("玩家 {} 的总在线时间尚未缓存，本次死亡不改变掉落规则", player.getName());
            playerDataManager.refreshTotalPlayTimeCache(player).exceptionally(error -> {
                Logger.error("刷新玩家 {} 的在线时间失败", uuid, error);
                return 0L;
            });
            return;
        }

        long playTime = playerDataManager.getCachedTotalPlayTime(uuid);
        long threshold = MainConfigFile.Death_Drop_After.getOrDefault();
        if (playTime <= threshold) {
            return;
        }

        // keepInventory 为 false 时服务端已经把背包放进 drops，再加一遍会复制物品
        if (!event.getKeepInventory()) {
            return;
        }
        for (ItemStack item : player.getInventory()) {
            if (item != null) {
                event.getDrops().add(item);
            }
        }
        event.setKeepInventory(false);
        Messages.DeathDropTip.send(player);
        Logger.debug("玩家 {} 的总在线时间 {} 秒超过 {} 秒，死亡掉落 {} 件物品",
                player.getName(), playTime, threshold, event.getDrops().size());
    }
}
