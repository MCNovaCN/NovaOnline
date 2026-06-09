package top.mcnova.novaOnline.menu;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.sql.Timestamp;
import java.util.concurrent.CompletableFuture;

import static top.mcnova.novaOnline.util.Components.mm;

public class RewardMenu {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private final Gui gui;

    public RewardMenu(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();

        gui = Gui.gui().title(mm(MainConfigFile.Menu.Menu_Title.getOrDefault())).rows(MainConfigFile.Menu.Menu_Rows.getOrDefault()).create();

        gui.setDefaultClickAction(event -> {
            event.setCancelled(true);
//            gui.close(event.getWhoClicked());
        });
    }

    public void open(Player player) {
        String ip = playerDataManager.getOrCachePlayerIp(player);
        if (ip == null || ip.isEmpty()) {
            player.sendMessage(mm("<red>无法获取您的IP地址，请重新进入服务器"));
            return;
        }
        if (playerDataManager.isLocalIp(ip)) {
            Messages.LocalIp.send(player);
            return;
        }

        plugin.getConfigManager().getRewardsFile().getRewardItemList().forEach(rewardItem -> {
            CompletableFuture<Long> playTimeFuture = playerDataManager.getPlayTime(player.getUniqueId(), rewardItem.getType())
                    .exceptionally(e -> {
                        Logger.error("获取玩家在线时间失败: " + e.getMessage(), e);
                        return 0L;
                    });

            CompletableFuture<Timestamp> lastReceiveRewardFuture = playerDataManager.getLatestReceiveRewardTime(player.getUniqueId(), ip, rewardItem.getRewardId())
                    .exceptionally(e -> {
                        Logger.error("获取玩家最后领取时间失败: " + e.getMessage(), e);
                        return null;
                    });

            CompletableFuture.allOf(playTimeFuture, lastReceiveRewardFuture)
                    .thenRun(() -> {
                        long onlineTime = playTimeFuture.join();
                        Timestamp lastReceiveRewardTime = lastReceiveRewardFuture.join();

                        plugin.getServer().getScheduler().runTask(plugin, () -> {
                            try {
                                GuiItem guiItem = rewardItem.createGuiItem(plugin, playerDataManager, gui, ip, onlineTime, lastReceiveRewardTime);
                                gui.setItem(rewardItem.getSlot(), guiItem);

                                Logger.debug("onlineTime: " + onlineTime);
                                Logger.debug("lastReceiveRewardTime: " + lastReceiveRewardTime);

                                gui.update();
                            } catch (Exception e) {
                                Logger.error("更新奖励菜单失败: " + e.getMessage(), e);
                                player.sendMessage(mm("<red>加载奖励数据时发生错误，请稍后再试"));
                            }
                        });
                    })
                    .exceptionally(e -> {
                        Logger.error("异步操作失败: " + e.getMessage(), e);
                        plugin.getServer().getScheduler().runTask(plugin, () -> player.sendMessage(mm("<red>系统繁忙，请稍后再试")));
                        return null;
                    });
        });

        gui.open(player);
    }
}
