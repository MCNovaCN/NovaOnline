package top.mcnova.novaOnline.menu;

import dev.triumphteam.gui.guis.Gui;
import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static top.mcnova.novaOnline.util.Components.mm;

/**
 * 在线奖励菜单。所有奖励数据先并行查完，再一次性填充并打开菜单，
 * 避免玩家点到还未加载完成的格子。
 */
public class RewardMenu {

    private final Main plugin;
    private final PlayerDataManager playerDataManager;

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

        int rows = MainConfigFile.Menu.Menu_Rows.getOrDefault();
        Gui gui = Gui.gui().title(mm(MainConfigFile.Menu.Menu_Title.getOrDefault())).rows(rows).create();
        gui.setDefaultClickAction(event -> event.setCancelled(true));

        List<CompletableFuture<RewardState>> pending = plugin.getConfigManager().getRewardsFile()
                .getRewardItemList().stream()
                .map(reward -> load(reward, player, ip))
                .toList();

        CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
                .thenRun(() -> plugin.getServer().getScheduler()
                        .runTask(plugin, () -> fillAndOpen(gui, rows, pending, player, ip)))
                .exceptionally(e -> {
                    Logger.error("加载玩家 {} 的在线奖励菜单失败", player.getName(), e);
                    player.sendMessage(mm("<red>加载奖励数据时发生错误，请稍后再试"));
                    return null;
                });
    }

    private CompletableFuture<RewardState> load(RewardItem reward, Player player, String ip) {
        UUID uuid = player.getUniqueId();
        return playerDataManager.getPlayTime(uuid, reward.getType())
                .thenCombine(
                        playerDataManager.getLatestReceiveRewardTime(uuid, ip, reward.getRewardId()),
                        (playTime, lastClaim) -> new RewardState(reward, playTime, lastClaim));
    }

    private void fillAndOpen(Gui gui, int rows, List<CompletableFuture<RewardState>> pending, Player player, String ip) {
        if (!player.isOnline()) {
            return;
        }

        int slotCount = rows * 9;
        for (CompletableFuture<RewardState> future : pending) {
            RewardState state = future.join();
            int slot = state.reward().getSlot();
            if (slot < 0 || slot >= slotCount) {
                Logger.warn("奖励 {} 的槽位 {} 超出菜单范围（0-{}），已跳过",
                        state.reward().getRewardId(), slot, slotCount - 1);
                continue;
            }
            gui.setItem(slot, state.reward()
                    .createGuiItem(plugin, playerDataManager, gui, ip, state.playTime(), state.lastClaim()));
        }
        gui.open(player);
    }

    private record RewardState(RewardItem reward, long playTime, Timestamp lastClaim) {
    }
}
