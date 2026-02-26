package top.mcnova.novaOnline.menu.model;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import top.mcnova.novaOnline.manager.PlayerDataManager;

import java.sql.Date;
import java.util.Calendar;
import java.util.function.Consumer;

public class RewardItem extends GuiItem {
    private PlayerDataManager playerDataManager;
    private final String rewardId;
    private final int slot;
    private final Type type;
    private final int limit;
    private long onlineTime = 0;
    private final long needTime;
    private final ItemStack canRewardItem;
    private final ItemStack cantRewardItem;
    private final ItemStack alreadyRewardedItem;
    private final ItemStack notStartedItem;
    private final ItemStack endedItem;
    private final java.util.Date startDate;
    private final java.util.Date endDate;
    private Date lastReceiveReward = null;
    private boolean clicked = false;
    private Gui gui;

    public RewardItem(String rewardId, int slot, Type type, int limit, java.util.Date startDate, java.util.Date endDate, long needTime, ItemStack canRewardItem, ItemStack cantRewardItem, ItemStack alreadyRewardedItem, ItemStack notStartedItem, ItemStack endedItem, Consumer<Player> canRewardAction, Consumer<Player> cantRewardAction, Consumer<Player> alreadyRewardedAction, Consumer<Player> notStartedAction, Consumer<Player> endedAction) {
        super(canRewardItem);
        this.rewardId = rewardId;
        this.slot = slot;
        this.type = type;
        this.limit = limit;
        this.startDate = startDate;
        this.endDate = endDate;
        this.needTime = needTime;
        this.canRewardItem = canRewardItem;
        this.cantRewardItem = cantRewardItem;
        this.alreadyRewardedItem = alreadyRewardedItem;
        this.notStartedItem = notStartedItem;
        this.endedItem = endedItem;

        setAction(event -> {
            Player player = (Player) event.getWhoClicked();
            if (isAlreadyRewarded() || clicked) {
                alreadyRewardedAction.accept(player);
            } else if (canReceiveReward()) {
                clicked = true;
                canRewardAction.accept(player);
                playerDataManager.setLastReceiveRewardTime(player, rewardId);
                setItemStack(alreadyRewardedItem);
            } else if (!isStarted()) {
                notStartedAction.accept(player);
            } else if (isEnded()) {
                endedAction.accept(player);
            } else {
                cantRewardAction.accept(player);
            }
            gui.update();
        });
    }

    private boolean isAlreadyRewarded() {
        return type.equals(Type.Once) && lastReceiveReward != null || lastReceiveReward != null && isInCooldown();
    }

    private boolean isInCooldown() {
        Calendar lastClaim = Calendar.getInstance();
        lastClaim.setTimeInMillis(lastReceiveReward.getTime());

        Calendar now = Calendar.getInstance();
        now.setTimeInMillis(System.currentTimeMillis());

        return switch (type) {
            //判断是不是同一天，同一周，同一个月，同一年
            case Once -> false;
            case Daily -> lastClaim.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                    lastClaim.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR);
            case Weekly -> lastClaim.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                    lastClaim.get(Calendar.WEEK_OF_YEAR) == now.get(Calendar.WEEK_OF_YEAR);
            case Monthly -> lastClaim.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                    lastClaim.get(Calendar.MONTH) == now.get(Calendar.MONTH);
            case Yearly -> lastClaim.get(Calendar.YEAR) == now.get(Calendar.YEAR);
        };
    }

    private boolean canReceiveReward() {
        return isWithinTimeRange() && onlineTime >= needTime;
    }

    private boolean isWithinTimeRange() {
        java.util.Date now = new java.util.Date();
        return (startDate == null || !now.before(startDate)) &&
                (endDate == null || !now.after(endDate));
    }

    private boolean isStarted() {
        java.util.Date now = new java.util.Date();
        return (startDate == null || !now.before(startDate));
    }

    private boolean isEnded() {
        java.util.Date now = new java.util.Date();
        return (endDate != null && now.after(endDate));
    }

    public void setItem(PlayerDataManager playerDataManager, Gui gui, long onlineTime, Date lastReceiveTime) {
        this.gui = gui;
        this.onlineTime = onlineTime;
        this.lastReceiveReward = lastReceiveTime;
        this.playerDataManager = playerDataManager;
        clicked = false;
        if (isAlreadyRewarded()) {
            setItemStack(alreadyRewardedItem);
        } else if (canReceiveReward()) {
            setItemStack(canRewardItem);
        } else if (!isStarted()) {
            setItemStack(notStartedItem);
        } else if (isEnded()) {
            setItemStack(endedItem);
        } else {
            setItemStack(cantRewardItem);
        }
        gui.setItem(slot, this);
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

    public long getNeedTime() {
        return needTime;
    }

    public ItemStack getCanRewardItem() {
        return canRewardItem;
    }

    public ItemStack getCantRewardItem() {
        return cantRewardItem;
    }

    public ItemStack getAlreadyRewardedItem() {
        return alreadyRewardedItem;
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
