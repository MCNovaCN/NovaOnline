package top.mcnova.novaOnline.menu.model;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager.TimeRange;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;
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

    public GuiItem createGuiItem(Main plugin, Gui gui, String ip, RewardStatus initial) {
        GuiItem guiItem = new GuiItem(buildIcon(initial));
        AtomicBoolean claiming = new AtomicBoolean(false);
        guiItem.setAction(event -> {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (!plugin.getConfigManager().getRewardsFile().getRewardItemList().contains(this)) {
                player.closeInventory();
                player.sendMessage("奖励配置已更新，请重新打开菜单");
                return;
            }
            if (!claiming.compareAndSet(false, true)) {
                return;
            }
            plugin.getRewardClaimService().claim(player, ip, this, status -> {
                RewardStatus display = status == RewardStatus.CAN_CLAIM ? RewardStatus.ALREADY_CLAIMED : status;
                runAction(status, player);
                guiItem.setItemStack(buildIcon(display));
                gui.update();
            }, () -> claiming.set(false));
        });
        return guiItem;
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

    public RewardStatus resolveStatus(long onlineTime, Timestamp lastClaim, LocalDateTime now) {
        if (lastClaim != null && (type == Type.Once || !lastClaim.toLocalDateTime().isBefore(type.range.startOf(now)))) {
            return RewardStatus.ALREADY_CLAIMED;
        }
        if (startDate != null && now.isBefore(startDate)) {
            return RewardStatus.NOT_STARTED;
        }
        if (endDate != null && now.isAfter(endDate)) {
            return RewardStatus.ENDED;
        }
        return onlineTime >= needTime ? RewardStatus.CAN_CLAIM : RewardStatus.CANNOT_CLAIM;
    }

    public enum Type {
        Once(TimeRange.TOTAL),
        Daily(TimeRange.DAILY),
        Weekly(TimeRange.WEEKLY),
        Monthly(TimeRange.MONTHLY),
        Yearly(TimeRange.YEARLY);

        private final TimeRange range;

        Type(TimeRange range) {
            this.range = range;
        }

        public TimeRange range() {
            return range;
        }

        public static Type fromString(String name) {
            for (Type type : values()) {
                if (type.name().equalsIgnoreCase(name)) {
                    return type;
                }
            }
            throw new IllegalArgumentException("未知奖励类型：" + name);
        }
    }
}
