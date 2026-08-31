package top.mcnova.novaOnline.menu.model;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.util.Logger;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.WeekFields;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class RewardItem {

    private final String rewardId;
    private final int slot;
    private final Type type;
    private final LocalDateTime startDate;
    private final LocalDateTime endDate;
    private final long needTime;
    private final RewardIcon icon;
    private final Map<RewardStatus, String> statusTexts;
    private final Map<RewardStatus, Consumer<Player>> actions;

    public RewardItem(String rewardId, int slot, Type type,
                      LocalDateTime startDate, LocalDateTime endDate, long needTime,
                      RewardIcon icon,
                      Map<RewardStatus, String> statusTexts,
                      Map<RewardStatus, Consumer<Player>> actions) {
        this.rewardId = rewardId;
        this.slot = slot;
        this.type = type;
        this.startDate = startDate;
        this.endDate = endDate;
        this.needTime = needTime;
        this.icon = icon;
        this.statusTexts = Map.copyOf(statusTexts);
        this.actions = Map.copyOf(actions);
    }

    public String getRewardId() {
        return rewardId;
    }

    public int getSlot() {
        return slot;
    }

    public Type getType() {
        return type;
    }

    public GuiItem createGuiItem(Main plugin, PlayerDataManager playerDataManager, Gui gui,
                                 String ip, long onlineTime, Timestamp lastClaim) {
        GuiItem guiItem = new GuiItem(buildIcon(resolveStatus(onlineTime, lastClaim)));
        AtomicBoolean claiming = new AtomicBoolean(false);

        guiItem.setAction(event -> {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }

            RewardStatus status = resolveStatus(onlineTime, lastClaim);
            if (status != RewardStatus.CAN_CLAIM) {
                runAction(status, player);
                return;
            }
            if (!claiming.compareAndSet(false, true)) {
                runAction(RewardStatus.ALREADY_CLAIMED, player);
                return;
            }

            claim(plugin, playerDataManager, gui, guiItem, player, ip, claiming);
        });

        return guiItem;
    }

    /**
     * 领取前重新读一次领取记录，避免同一玩家多开菜单或换号同 IP 重复领取。
     */
    private void claim(Main plugin, PlayerDataManager playerDataManager, Gui gui, GuiItem guiItem,
                       Player player, String ip, AtomicBoolean claiming) {
        playerDataManager.getLatestReceiveRewardTime(player.getUniqueId(), ip, rewardId)
                .thenCompose(latest -> isAlreadyClaimed(latest)
                        ? CompletableFuture.completedFuture(false)
                        : playerDataManager.recordRewardClaim(player.getUniqueId(), rewardId, ip).thenApply(ignored -> true))
                .thenAccept(claimed -> plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (claimed) {
                        runAction(RewardStatus.CAN_CLAIM, player);
                        guiItem.setItemStack(buildIcon(RewardStatus.ALREADY_CLAIMED));
                    } else {
                        runAction(RewardStatus.ALREADY_CLAIMED, player);
                    }
                    gui.update();
                }))
                .exceptionally(e -> {
                    claiming.set(false);
                    Logger.error("玩家 {} 领取奖励 {} 失败", player.getName(), rewardId, e);
                    plugin.getServer().getScheduler().runTask(plugin, () -> runAction(RewardStatus.CANNOT_CLAIM, player));
                    return null;
                });
    }

    private ItemStack buildIcon(RewardStatus status) {
        return icon.toItemStack(statusTexts.get(status));
    }

    private void runAction(RewardStatus status, Player player) {
        Consumer<Player> action = actions.get(status);
        if (action != null) {
            action.accept(player);
        }
    }

    public RewardStatus resolveStatus(long onlineTime, Timestamp lastClaim) {
        if (isAlreadyClaimed(lastClaim)) {
            return RewardStatus.ALREADY_CLAIMED;
        }
        LocalDateTime now = LocalDateTime.now();
        if (startDate != null && now.isBefore(startDate)) {
            return RewardStatus.NOT_STARTED;
        }
        if (endDate != null && now.isAfter(endDate)) {
            return RewardStatus.ENDED;
        }
        return onlineTime >= needTime ? RewardStatus.CAN_CLAIM : RewardStatus.CANNOT_CLAIM;
    }

    /**
     * 判断上次领取时间是否仍处于当前周期内。周的划分与在线时长统计一致，都以周一为起点。
     */
    private boolean isAlreadyClaimed(Timestamp lastClaim) {
        if (lastClaim == null) {
            return false;
        }
        LocalDateTime claimedAt = lastClaim.toLocalDateTime();
        LocalDateTime now = LocalDateTime.now();
        return switch (type) {
            case Once -> true;
            case Daily -> claimedAt.toLocalDate().equals(now.toLocalDate());
            case Weekly -> sameIsoWeek(claimedAt, now);
            case Monthly -> claimedAt.getYear() == now.getYear() && claimedAt.getMonth() == now.getMonth();
            case Yearly -> claimedAt.getYear() == now.getYear();
        };
    }

    private static boolean sameIsoWeek(LocalDateTime left, LocalDateTime right) {
        return left.get(WeekFields.ISO.weekBasedYear()) == right.get(WeekFields.ISO.weekBasedYear())
                && left.get(WeekFields.ISO.weekOfWeekBasedYear()) == right.get(WeekFields.ISO.weekOfWeekBasedYear());
    }

    public enum Type {
        Once,
        Daily,
        Weekly,
        Monthly,
        Yearly;

        public static Type fromString(String name) {
            for (Type type : values()) {
                if (type.name().equalsIgnoreCase(name)) {
                    return type;
                }
            }
            return Once;
        }
    }
}
