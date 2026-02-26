package top.mcnova.novaOnline.menu;

import dev.triumphteam.gui.guis.Gui;
import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.net.InetSocketAddress;
import java.sql.Date;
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

//        GuiItem item = ItemBuilder.from(Material.DIAMOND).name("在家10分钟奖励").asGuiItem(event -> {
//            if (event.getWhoClicked() instanceof Player player) {
//                player.give(ItemBuilder.from(Material.DIAMOND).amount(3).build());
//            }
//        });
    }

    public String getPlayerIP(Player player) {
        try {
            InetSocketAddress address = player.getAddress();
            if (address == null) {
                return null;
            }
            return address.getHostName();
        } catch (Exception e) {
            Logger.error("获取玩家IP地址失败: {}", e.getMessage());
            return null;
        }
    }

    public void open(Player player) {
        if (!playerDataManager.isPlayerIpCached(player)) {
            Messages.TotalTimeNotCached.send(player);
            return;
        }
        String hostName = playerDataManager.getCachedPlayerIp(player);
        if (hostName == null) {
            player.sendMessage(mm("<red>无法获取您的IP地址，请重新进入服务器"));
            return;
        }
        if (hostName.startsWith("127.0.0.") || hostName.startsWith("192.168.") || hostName.equalsIgnoreCase("localhost")) {
            Messages.LocalIp.send(player);
            return;
        }

        plugin.getConfigManager().getRewardsFile().getRewardItemList().forEach(rewardItem -> {
            CompletableFuture<Long> playTimeFuture = playerDataManager.getPlayTime(player.getUniqueId(), rewardItem.getType() == RewardItem.Type.Once ? RewardItem.Type.Daily : rewardItem.getType())
                    .exceptionally(e -> {
                        Logger.error("获取玩家在线时间失败: " + e.getMessage(), e);
                        return 0L;
                    });

            CompletableFuture<Date> lastReceiveRewardFuture = playerDataManager.getLastReceiveRewardTime(player.getUniqueId(), rewardItem.getRewardId())
                    .exceptionally(e -> {
                        Logger.error("获取玩家最后领取时间失败: " + e.getMessage(), e);
                        return null;
                    });

            CompletableFuture<Date> lastReceiveRewardFutureByIp = playerDataManager.getLastReceiveRewardTimeByIp(hostName, rewardItem.getRewardId())
                    .exceptionally(e -> {
                        Logger.error("获取IP最后领取时间失败: " + e.getMessage(), e);
                        return null;
                    });

            CompletableFuture.allOf(playTimeFuture, lastReceiveRewardFuture, lastReceiveRewardFutureByIp)
                    .thenRun(() -> {
                        try {
                            Long onlineTime = playTimeFuture.join();
                            Date lastReceiveRewardTime = lastReceiveRewardFuture.join();
                            Date lastReceiveRewardTimeByIp = lastReceiveRewardFutureByIp.join();

                            rewardItem.setItem(playerDataManager, gui, onlineTime, lastReceiveRewardTimeByIp == null ? lastReceiveRewardTime : lastReceiveRewardTimeByIp);

                            Logger.debug("onlineTime: " + onlineTime);
                            Logger.debug("lastReceiveRewardTime: " + lastReceiveRewardTime);
                            Logger.debug("lastReceiveRewardTimeByIp: " + lastReceiveRewardTimeByIp);

                            gui.update();
                        } catch (Exception e) {
                            Logger.error("更新奖励菜单失败: " + e.getMessage(), e);
                            player.sendMessage(mm("<red>加载奖励数据时发生错误，请稍后再试"));
                        }
                    })
                    .exceptionally(e -> {
                        Logger.error("异步操作失败: " + e.getMessage(), e);
                        player.sendMessage(mm("<red>系统繁忙，请稍后再试"));
                        return null;
                    });
        });

        gui.open(player);
    }
}
