package top.mcnova.novaOnline.menu.model;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.util.ItemBuilder;

import java.sql.Date;
import java.util.*;
import java.util.function.Consumer;

import static top.mcnova.novaOnline.util.Components.mm;

public class RewardItem extends GuiItem {
    private PlayerDataManager playerDataManager;
    private final String rewardId;
    private final int slot;
    private final Type type;
    private final long needTime;
    private final java.util.Date startDate;
    private final java.util.Date endDate;
    private Date lastReceiveReward = null;
    private boolean clicked = false;
    private Gui gui;
    private long onlineTime = 0;

    // 图标构建数据
    private final Material iconMaterial;
    private final int iconAmount;
    private final String iconName;
    private final List<String> iconLore;
    private final Map<Enchantment, Integer> iconEnchantments;
    private final Set<ItemFlag> iconFlags;

    // 状态文本映射
    private final Map<String, String> statusTextMap;

    // 动作映射
    private final Map<String, Consumer<Player>> actionMap;

    public RewardItem(String rewardId, int slot, Type type, java.util.Date startDate, java.util.Date endDate, long needTime,
                      Material iconMaterial, int iconAmount, String iconName, List<String> iconLore,
                      Map<Enchantment, Integer> iconEnchantments, Set<ItemFlag> iconFlags,
                      Map<String, String> statusTextMap, Map<String, Consumer<Player>> actionMap) {
        super(new ItemStack(Material.STONE));
        this.rewardId = rewardId;
        this.slot = slot;
        this.type = type;
        this.startDate = startDate;
        this.endDate = endDate;
        this.needTime = needTime;
        this.iconMaterial = iconMaterial;
        this.iconAmount = iconAmount;
        this.iconName = iconName;
        this.iconLore = iconLore;
        this.iconEnchantments = iconEnchantments;
        this.iconFlags = iconFlags;
        this.statusTextMap = statusTextMap;
        this.actionMap = actionMap;

        setAction(event -> {
            Player player = (Player) event.getWhoClicked();
            if (isAlreadyRewarded() || clicked) {
                actionMap.getOrDefault("on-already-claimed", p -> {}).accept(player);
            } else if (canReceiveReward()) {
                clicked = true;
                actionMap.getOrDefault("on-claim", p -> {}).accept(player);
                playerDataManager.setLastReceiveRewardTime(player, rewardId);
            } else if (!isStarted()) {
                actionMap.getOrDefault("on-not-started", p -> {}).accept(player);
            } else if (isEnded()) {
                actionMap.getOrDefault("on-ended", p -> {}).accept(player);
            } else {
                actionMap.getOrDefault("on-cannot-claim", p -> {}).accept(player);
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

    /**
     * 根据状态构建对应的 ItemStack
     */
    private ItemStack buildItemForStatus(String statusKey) {
        ItemBuilder builder = new ItemBuilder(iconMaterial, iconAmount);
        builder.displayName(mm(iconName));

        List<Component> loreComponents = new ArrayList<>();
        for (String loreLine : iconLore) {
            if (loreLine.equals("{status}")) {
                String statusText = statusTextMap.get(statusKey);
                if (statusText != null && !statusText.isEmpty()) {
                    loreComponents.add(mm(statusText));
                }
            } else if (!loreLine.isEmpty()) {
                loreComponents.add(mm(loreLine));
            } else {
                loreComponents.add(Component.empty());
            }
        }
        builder.lore(loreComponents);

        if (!iconEnchantments.isEmpty()) {
            builder.enchantment(iconEnchantments);
        }
        if (!iconFlags.isEmpty()) {
            builder.hideFlag(iconFlags.toArray(new ItemFlag[0]));
        }

        return builder.build();
    }

    public void setItem(PlayerDataManager playerDataManager, Gui gui, long onlineTime, Date lastReceiveTime) {
        this.gui = gui;
        this.onlineTime = onlineTime;
        this.lastReceiveReward = lastReceiveTime;
        this.playerDataManager = playerDataManager;
        clicked = false;

        ItemStack itemStack;
        if (isAlreadyRewarded()) {
            itemStack = buildItemForStatus("already-claimed");
        } else if (canReceiveReward()) {
            itemStack = buildItemForStatus("can-claim");
        } else if (!isStarted()) {
            itemStack = buildItemForStatus("not-started");
        } else if (isEnded()) {
            itemStack = buildItemForStatus("ended");
        } else {
            itemStack = buildItemForStatus("cannot-claim");
        }
        setItemStack(itemStack);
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
