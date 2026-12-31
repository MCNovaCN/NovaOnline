package top.mcnova.novaOnline.manager;

import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager.Claim;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.menu.model.RewardStatus;
import top.mcnova.novaOnline.util.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** 主线程负责确认发放。断线、重载或停服导致无法发放时只撤销本次领取。 */
public final class RewardClaimService {
    private final Main plugin;
    private final PlayerDataManager data;
    private final Set<CompletableFuture<Claim>> pending = new HashSet<>();
    private final Set<CompletableFuture<Void>> confirmations = ConcurrentHashMap.newKeySet();

    public RewardClaimService(Main plugin) {
        this.plugin = plugin;
        this.data = plugin.getPlayerDataManager();
    }

    public void claim(Player player, String ip, RewardItem reward, Consumer<RewardStatus> finish, Runnable reset) {
        var request = data.tryClaim(player.getUniqueId(), ip, reward);
        pending.add(request);
        request.whenCompleteAsync((claim, error) -> {
            if (!pending.remove(request)) {
                return;
            }
            reset.run();
            if (error != null) {
                boolean busy = error instanceof java.util.concurrent.RejectedExecutionException;
                if (!busy) Logger.error("玩家 {} 领取奖励 {} 失败", player.getName(), reward.getRewardId(), error);
                if (player.isOnline()) {
                    player.sendMessage(busy ? "领取请求较多，请稍后重试" : "领取状态暂时无法确认，请稍后重新打开菜单");
                }
                return;
            }
            if (!player.isOnline() || !plugin.getConfigManager().getRewardsFile().getRewardItemList().contains(reward)) {
                track(claim, data.cancelUndelivered(claim));
                return;
            }
            boolean completed = false;
            try {
                finish.accept(claim.status());
                completed = true;
            } catch (RuntimeException ex) {
                Logger.error("执行玩家 {} 的奖励 {} 动作失败，领取记录 ID 为 {}",
                        player.getName(), reward.getRewardId(), claim.id(), ex);
            } finally {
                // 动作可能已经部分执行，失败时保留记录供核对，不能删除后自动重发。
                if (claim.status() == RewardStatus.CAN_CLAIM) {
                    track(claim, data.finishDelivery(claim, completed));
                }
            }
        }, plugin.getServer().getScheduler().getMainThreadExecutor(plugin));
    }

    private void track(Claim claim, CompletableFuture<Void> write) {
        confirmations.add(write);
        write.whenComplete((ignored, failure) -> {
            confirmations.remove(write);
            if (failure != null) {
                Logger.error("写入奖励发放状态失败，请核对领取记录 {}", claim.id(), failure);
            }
        });
    }

    public CompletableFuture<Void> stop() {
        var writes = new ArrayList<>(confirmations);
        for (var request : pending) {
            writes.add(request.thenCompose(data::cancelUndelivered));
        }
        pending.clear();
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }
}
