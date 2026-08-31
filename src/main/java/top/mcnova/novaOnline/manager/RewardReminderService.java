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

import java.sql.Timestamp;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 定期扫描在线玩家，在玩家刚满足某个奖励的领取条件时发一条可点击的提醒。
 * <p>
 * 同一次登录内每个奖励只提醒一次：玩家退出时忘记记录，奖励变为不可领取时也会清掉，
 * 因此下个周期重新满足条件时会再提醒。
 */
public class RewardReminderService {

    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private final Map<UUID, Set<String>> remindedRewards = new ConcurrentHashMap<>();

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
    }

    public void forget(UUID uuid) {
        remindedRewards.remove(uuid);
    }
    private void remindOnlinePlayers() {
        List<RewardItem> rewards = plugin.getConfigManager().getRewardsFile().getRewardItemList();
        if (rewards.isEmpty()) {
            return;
        }
        Bukkit.getOnlinePlayers().forEach(player -> remind(player, rewards));
    }

    private void remind(Player player, List<RewardItem> rewards) {
        String ip = playerDataManager.getOrCachePlayerIp(player);
        if (ip == null || ip.isEmpty() || playerDataManager.isLocalIp(ip)) {
            // 内网/本地 IP 本来就领不了奖励，提醒没有意义
            return;
        }

        UUID uuid = player.getUniqueId();
        Map<RewardItem.Type, CompletableFuture<Long>> playTimes = new EnumMap<>(RewardItem.Type.class);
        for (RewardItem reward : rewards) {
            playTimes.computeIfAbsent(reward.getType(), type -> playerDataManager.getPlayTime(uuid, type));
        }
        CompletableFuture<Map<String, Timestamp>> claims = playerDataManager.getLatestReceiveRewardTimes(uuid, ip);

        CompletableFuture<?>[] pending = Stream.concat(playTimes.values().stream(), Stream.of(claims))
                .toArray(CompletableFuture[]::new);

        CompletableFuture.allOf(pending)
                .thenRun(() -> send(player, rewards, playTimes, claims.join()))
                .exceptionally(e -> {
                    Logger.error("检查玩家 {} 的可领取奖励失败", player.getName(), e);
                    return null;
                });
    }

    private void send(Player player, List<RewardItem> rewards,
                      Map<RewardItem.Type, CompletableFuture<Long>> playTimes,
                      Map<String, Timestamp> claims) {
        Set<String> reminded = remindedRewards.computeIfAbsent(player.getUniqueId(), uuid -> ConcurrentHashMap.newKeySet());

        int newlyClaimable = 0;
        for (RewardItem reward : rewards) {
            long playTime = playTimes.get(reward.getType()).join();
            RewardStatus status = reward.resolveStatus(playTime, claims.get(reward.getRewardId()));
            if (status != RewardStatus.CAN_CLAIM) {
                reminded.remove(reward.getRewardId());
            } else if (reminded.add(reward.getRewardId())) {
                newlyClaimable++;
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
