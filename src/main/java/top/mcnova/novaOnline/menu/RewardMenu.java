package top.mcnova.novaOnline.menu;

import dev.triumphteam.gui.guis.Gui;
import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.menu.model.RewardStatus;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static top.mcnova.novaOnline.util.Components.mm;

/**
 * 在线奖励菜单。所有奖励数据先并行查完，再一次性填充并打开菜单，
 * 避免玩家点到还未加载完成的格子。
 */
public class RewardMenu {

    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private final Set<Player> opening = new HashSet<>();

    public RewardMenu(Main plugin) {
        this.plugin = plugin;
        this.playerDataManager = plugin.getPlayerDataManager();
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

        if (!opening.add(player)) return;
        List<RewardItem> rewards = plugin.getConfigManager().getRewardsFile().getRewardItemList();
        playerDataManager.rewardStatuses(player.getUniqueId(), ip, rewards)
                .whenCompleteAsync((statuses, error) -> {
                    opening.remove(player);
                    if (!player.isOnline() || !rewards.equals(plugin.getConfigManager().getRewardsFile().getRewardItemList())) {
                        return;
                    }
                    if (error != null) {
                        Logger.error("加载玩家 {} 的在线奖励菜单失败", player.getName(), error);
                        player.sendMessage(mm("<red>加载奖励数据时发生错误，请稍后再试"));
                        return;
                    }
                    fillAndOpen(player, ip, statuses);
                }, plugin.getServer().getScheduler().getMainThreadExecutor(plugin));
    }

    private void fillAndOpen(Player player, String ip, Map<RewardItem, RewardStatus> statuses) {
        int rows = Math.clamp(MainConfigFile.Menu.Menu_Rows.getOrDefault(), 1, 6);
        Gui gui = Gui.gui().title(mm(MainConfigFile.Menu.Menu_Title.getOrDefault())).rows(rows)
                .disableAllInteractions().create();
        for (var entry : statuses.entrySet()) {
            RewardItem reward = entry.getKey();
            gui.setItem(reward.getSlot(), reward.createGuiItem(plugin, gui, ip, entry.getValue()));
        }
        gui.open(player);
    }
}
