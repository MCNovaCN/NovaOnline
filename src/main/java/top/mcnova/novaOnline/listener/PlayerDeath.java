package top.mcnova.novaOnline.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.util.UUID;

public class PlayerDeath implements Listener {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;

    public PlayerDeath(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!MainConfigFile.Enable_Death_Drop.getOrDefault()) {
            return;
        }
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        Logger.debug("getKeepInventory={}", event.getKeepInventory());
        long playTime;
        if (playerDataManager.isTotalPlayTimeCached(uuid)) {
            playTime = playerDataManager.getCachedTotalPlayTime(uuid);
        } else {
            Logger.debug("玩家 {} 的总在线时间尚未缓存，本次死亡不改变掉落规则", player.getName());
            playerDataManager.refreshTotalPlayTimeCache(player);
            return;
        }
        Logger.debug("玩家 {} 的总在线时间: {}", player.getName(), playTime);
        Logger.debug("游玩服务器多久之后死亡掉落: {}", MainConfigFile.Death_Drop_After.getOrDefault());
        if (playTime > MainConfigFile.Death_Drop_After.getOrDefault()) {
            PlayerInventory inventory = player.getInventory();
            for (ItemStack item : inventory) {
                if (item == null) {
                    Logger.debug("<red>Item stack is null");
                } else {
                    Logger.debug("Item stack: {}", item);
                    event.getDrops().add(item);
                }
            }

            event.setKeepInventory(false);
            Messages.DeathDropTip.send(player);
            Logger.debug("玩家 {} 的总在线时间超过 {} 秒，死亡掉落物品，物品数量：{}", player.getName(), MainConfigFile.Death_Drop_After.getOrDefault(), event.getDrops().size());
//            inventory.forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
        }
    }

    @EventHandler
    public void onPlayerPostRespawn(PlayerRespawnEvent event) {

    }


}
