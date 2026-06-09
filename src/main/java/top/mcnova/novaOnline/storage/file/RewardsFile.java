package top.mcnova.novaOnline.storage.file;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.base.BaseYamlConfig;
import top.mcnova.novaOnline.util.ItemBuilder;
import top.mcnova.novaOnline.util.Logger;
import top.mcnova.novaOnline.util.ToastUtil;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

import static top.mcnova.novaOnline.util.Components.mm;

public class RewardsFile extends BaseYamlConfig {

    private final List<RewardItem> rewardItemList = new ArrayList<>();

    public RewardsFile(JavaPlugin plugin) {
        super(plugin, "rewards");
    }

    @Override
    public void load() {
        super.load();
        rewardItemList.clear();

        ConfigurationSection rewardListSection = config.getConfigurationSection("rewards");
        if (rewardListSection == null) {
            rewardListSection = config.createSection("rewards");
        }

        ConfigurationSection finalRewardsSection = rewardListSection;
        rewardListSection.getKeys(false).forEach(rewardId -> {
            ConfigurationSection rewardSection = finalRewardsSection.getConfigurationSection(rewardId);
            if (rewardSection == null) {
                rewardSection = finalRewardsSection.createSection(rewardId);
            }
            loadRewardItem(rewardId, rewardSection);
        });
    }

    private void loadRewardItem(String rewardId, ConfigurationSection section) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

        // 解析日期
        Date startDate = null;
        Date endDate = null;
        String startDateText = section.getString("start-date");
        String endDateText = section.getString("end-date");
        if (startDateText != null && !startDateText.isEmpty()) {
            try {
                startDate = sdf.parse(startDateText);
            } catch (ParseException e) {
                Logger.error("奖励 {} 的开始日期格式错误: {}", rewardId, startDateText);
            }
        }
        if (endDateText != null && !endDateText.isEmpty()) {
            try {
                endDate = sdf.parse(endDateText);
            } catch (ParseException e) {
                Logger.error("奖励 {} 的结束日期格式错误: {}", rewardId, endDateText);
            }
        }

        // 解析在线时间需求（支持 10m / 2h / 1d 等格式）
        long needTime = parseTimeString(section.getString("need-online-time", "0"));

        // 解析图标
        ParsedIcon icon = parseIcon(section.getConfigurationSection("icon"));

        // 解析状态文本
        Map<String, String> statusTextMap = new LinkedHashMap<>();
        ConfigurationSection statusSection = section.getConfigurationSection("status-text");
        if (statusSection != null) {
            for (String key : statusSection.getKeys(false)) {
                statusTextMap.put(key, statusSection.getString(key, ""));
            }
        }

        // 解析动作
        Map<String, Consumer<Player>> actionMap = parseActions(section.getConfigurationSection("actions"));

        rewardItemList.add(new RewardItem(
                rewardId,
                section.getInt("slot"),
                RewardItem.Type.fromString(section.getString("type")),
                startDate, endDate,
                needTime,
                icon.material, icon.amount, icon.name, icon.lore,
                icon.enchantments, icon.flags,
                statusTextMap, actionMap
        ));
    }

    /**
     * 解析图标配置段
     */
    private ParsedIcon parseIcon(ConfigurationSection iconSection) {
        ParsedIcon icon = new ParsedIcon();
        if (iconSection == null) return icon;

        String materialName = iconSection.getString("material", "STONE");
        Material material = Material.matchMaterial(materialName);
        icon.material = material != null ? material : Material.STONE;
        icon.amount = iconSection.getInt("amount", 1);
        icon.name = iconSection.getString("name", "");
        icon.lore = iconSection.getStringList("lore");

        // 解析附魔
        List<String> enchantList = iconSection.getStringList("enchantments");
        for (String enchStr : enchantList) {
            if (enchStr == null || enchStr.isEmpty()) continue;
            String[] parts = enchStr.split(":");
            if (parts.length < 2) continue;
            try {
                NamespacedKey key = NamespacedKey.minecraft(parts[0].toLowerCase());
                Enchantment ench = Registry.ENCHANTMENT.get(key);
                int level = Integer.parseInt(parts[1]);
                if (ench != null) {
                    icon.enchantments.put(ench, level);
                } else {
                    Logger.warn("未知的附魔: {}", parts[0]);
                }
            } catch (NumberFormatException e) {
                Logger.warn("附魔等级格式错误: {}", enchStr);
            }
        }

        // 解析 ItemFlag
        String flagsStr = iconSection.getString("flags", "");
        if (!flagsStr.isEmpty()) {
            for (String flagName : flagsStr.split(",")) {
                try {
                    icon.flags.add(ItemFlag.valueOf(flagName.trim().toUpperCase()));
                } catch (IllegalArgumentException e) {
                    Logger.warn("未知的 ItemFlag: {}", flagName.trim());
                }
            }
        }

        return icon;
    }

    /**
     * 解析时间字符串，支持人类可读格式
     * <ul>
     *   <li>纯数字 → 秒</li>
     *   <li>10s → 10 秒</li>
     *   <li>5m → 5 分钟 (300 秒)</li>
     *   <li>2h → 2 小时 (7200 秒)</li>
     *   <li>1d → 1 天 (86400 秒)</li>
     * </ul>
     */
    public static long parseTimeString(String timeStr) {
        if (timeStr == null || timeStr.isEmpty()) return 0;
        try {
            return Long.parseLong(timeStr);
        } catch (NumberFormatException e) {
            String numPart = timeStr.replaceAll("[^0-9]", "");
            String unitPart = timeStr.replaceAll("[0-9]", "").toLowerCase().trim();
            if (numPart.isEmpty()) return 0;
            long num = Long.parseLong(numPart);
            return switch (unitPart) {
                case "s" -> num;
                case "m" -> num * 60;
                case "h" -> num * 3600;
                case "d" -> num * 86400;
                default -> num; // 无法识别的单位，按秒处理
            };
        }
    }

    /**
     * 解析动作配置段
     */
    private Map<String, Consumer<Player>> parseActions(ConfigurationSection actionsSection) {
        Map<String, Consumer<Player>> actionMap = new LinkedHashMap<>();
        if (actionsSection == null) return actionMap;

        for (String actionKey : actionsSection.getKeys(false)) {
            List<String> actionList = actionsSection.getStringList(actionKey);
            actionMap.put(actionKey, player ->
                    actionList.forEach(action -> doAction(player, action))
            );
        }
        return actionMap;
    }

    private void doAction(Player player, String action) {
        if (action.isEmpty()) {
            return;
        }
        if (action.equalsIgnoreCase("close")) {
            player.closeInventory();
            return;
        }
        if (!action.contains(":")) {
            return;
        }
        String[] split = action.split(":");
        String operationType = split[0];
        String operation = action.substring(operationType.length() + 1);
        Logger.debug("type: " + operationType);
        Logger.debug("action: " + operation);
        switch (operationType) {
            case "give":
                String[] s = operation.split(" ");
                String material = s[0];
                String amount = s[1];
                player.getInventory().addItem(new ItemBuilder(Material.matchMaterial(material), Integer.parseInt(amount)).build());
                break;
            case "command":
                player.performCommand(operation.replace("%player%", player.getName()));
                break;
            case "console":
                getPlugin().getServer().dispatchCommand(getPlugin().getServer().getConsoleSender(), operation.replace("%player%", player.getName()));
                break;
            case "message":
                player.sendMessage(mm(operation, Placeholder.component("player_name", player.name())));
                break;
            case "broadcast":
                getPlugin().getServer().broadcast(mm(operation, Placeholder.component("player_name", player.name())));
                break;
            case "sound":
                String[] ss = operation.split(" ");
                String soundName = convertSoundName(ss[0]);
                float volume = Float.parseFloat(ss[1]);
                float pitch = Float.parseFloat(ss[2]);
                player.playSound(player.getLocation(), soundName, volume, pitch);
                break;
            case "title":
                String[] st = operation.split(":");
                Component title = mm(st[0]);
                Component subTitle = mm(st[1]);
                int fadeIn = Integer.parseInt(st[2]);
                int stay = Integer.parseInt(st[3]);
                int fadeOut = Integer.parseInt(st[4]);
                player.showTitle(Title.title(title, subTitle, Title.Times.times(Duration.ofMillis(fadeIn), Duration.ofMillis(stay), Duration.ofMillis(fadeOut))));
                break;
            case "actionbar":
                player.sendActionBar(mm(operation));
                break;
            case "toast":
                String[] st1 = operation.split(":");
                String icon = st1[0];
                String message = st1[1];
                String style = st1[2];
                Main.getToastUtil().showToast(player, icon, message, ToastUtil.Style.fromString(style));
                break;
            default:
                break;
        }
    }

    /**
     * 将旧版 Bukkit Sound 枚举名（如 ENTITY_PLAYER_LEVELUP）转换为 1.21+ 命名空间格式（如 entity.player.levelup）
     * 如果已经是点分隔格式则原样返回
     */
    private static String convertSoundName(String name) {
        // 已包含 . 的视为新格式，直接返回
        if (name.contains(".")) {
            return name;
        }
        // 旧格式：全大写+下划线 → 全小写+点分隔
        return name.toLowerCase(java.util.Locale.ENGLISH).replace('_', '.');
    }

    public List<RewardItem> getRewardItemList() {
        return rewardItemList;
    }

    /**
     * 图标解析结果
     */
    private static class ParsedIcon {
        Material material = Material.STONE;
        int amount = 1;
        String name = "";
        List<String> lore = new ArrayList<>();
        Map<Enchantment, Integer> enchantments = new HashMap<>();
        Set<ItemFlag> flags = new HashSet<>();
    }
}
