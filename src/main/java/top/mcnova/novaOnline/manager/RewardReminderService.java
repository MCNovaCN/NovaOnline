package top.mcnova.novaOnline.manager;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.RewardMenuPrompt;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.menu.model.RewardStatus;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 定期扫描在线玩家，在玩家刚满足某个奖励的领取条件时发一条可点击的提醒。
 * <p>
 * 同一次登录内每个奖励只提醒一次：玩家退出时忘记记录，奖励变为不可领取时也会清掉，
 * 因此下个周期重新满足条件时会再提醒。
 */
public class RewardReminderService {

    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private final Map<UUID, Map<String, LocalDateTime>> remindedRewards = new HashMap<>();
    private final ArrayDeque<UUID> queue = new ArrayDeque<>();
    private int active;

    private BukkitTask task;

    public RewardReminderService(Main plugin) {
        this.plugin = plugin;
        this.playerDataManager = plugin.getPlayerDataManager();
    }

    public void start() {
        reload();
    }

    public void reload() {
        stop();
        if (!MainConfigFile.Enable_Reward_Reminder.getOrDefault()) {
            Logger.info("<yellow>奖励领取提醒已关闭");
            return;
        }

        int intervalSeconds = Math.max(1, MainConfigFile.Reward_Reminder_Interval.getOrDefault());
        long intervalTicks = intervalSeconds * 20L;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::remindOnlinePlayers, intervalTicks, intervalTicks);
        Logger.info("<green>奖励领取提醒已开启，检查间隔：<gold>{}<green> 秒", intervalSeconds);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        remindedRewards.clear();
        queue.clear();
        active = 0;
    }

    public void forget(UUID uuid) {
        remindedRewards.remove(uuid);
    }
    private void remindOnlinePlayers() {
        List<RewardItem> rewards = plugin.getConfigManager().getRewardsFile().getRewardItemList();
        if (rewards.isEmpty() || active != 0 || !queue.isEmpty()) {
            return;
        }
        Bukkit.getOnlinePlayers().forEach(player -> queue.add(player.getUniqueId()));
        drain(rewards);
    }

    private void drain(List<RewardItem> rewards) {
        // 每位玩家需要两次查询。限制并发，避免一次扫描占满查询队列。
        while (active < 8 && !queue.isEmpty()) {
            Player player = Bukkit.getPlayer(queue.removeFirst());
            if (player != null) remind(player, rewards);
        }
    }

    private void remind(Player player, List<RewardItem> rewards) {
        String ip = playerDataManager.getOrCachePlayerIp(player);
        if (ip == null || ip.isEmpty() || playerDataManager.isLocalIp(ip)) {
            // 内网/本地 IP 本来就领不了奖励，提醒没有意义
            return;
        }

        UUID uuid = player.getUniqueId();
        BukkitTask currentTask = task;
        active++;
        playerDataManager.rewardStatuses(uuid, ip, rewards).whenCompleteAsync((statuses, error) -> {
            if (task != currentTask) return;
            active--;
            try {
                if (error != null) {
                    Logger.error("检查玩家 {} 的可领取奖励失败", uuid, error);
                } else if (player.isOnline()) {
                    send(player, statuses);
                }
            } finally {
                drain(rewards);
            }
        }, action -> Bukkit.getScheduler().runTask(plugin, action));
    }

    private void send(Player player, Map<RewardItem, RewardStatus> statuses) {
        var reminded = remindedRewards.computeIfAbsent(player.getUniqueId(), uuid -> new HashMap<>());
        LocalDateTime now = LocalDateTime.now();

        int newlyClaimable = 0;
        for (var entry : statuses.entrySet()) {
            RewardItem reward = entry.getKey();
            if (entry.getValue() != RewardStatus.CAN_CLAIM) {
                reminded.remove(reward.getRewardId());
            } else {
                LocalDateTime period = reward.getType().range().startOf(now);
                if (!period.equals(reminded.put(reward.getRewardId(), period))) newlyClaimable++;
            }
        }

        if (newlyClaimable == 0 || !player.isOnline()) {
            return;
        }
        Component message = Messages.RewardClaimReminder.get(
                Placeholder.unparsed("reward_count", String.valueOf(newlyClaimable)));
        player.sendMessage(RewardMenuPrompt.clickable(message));
        Logger.debug("已提醒玩家 {} 有 {} 个奖励可领取", player.getName(), newlyClaimable);
    }
}
