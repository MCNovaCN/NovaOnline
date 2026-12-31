package top.mcnova.novaOnline.storage.file;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.action.RewardActions;
import top.mcnova.novaOnline.menu.model.RewardIcon;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.menu.model.RewardStatus;
import top.mcnova.novaOnline.storage.base.BaseYamlConfig;
import top.mcnova.novaOnline.util.Durations;
import top.mcnova.novaOnline.util.Logger;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class RewardsFile extends BaseYamlConfig {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);

    private final RewardActions rewardActions;
    private final List<RewardItem> rewardItemList = new ArrayList<>();

    public RewardsFile(Main plugin) {
        super(plugin, "rewards");
        this.rewardActions = new RewardActions(plugin);
    }

    public List<RewardItem> getRewardItemList() {
        return List.copyOf(rewardItemList);
    }

    @Override
    public void load() {
        super.load();
        rewardItemList.clear();

        ConfigurationSection rewards = config.getConfigurationSection("rewards");
        if (rewards == null) {
            Logger.warn("rewards.yml 中没有 rewards 节点，奖励菜单将为空");
            return;
        }

        int slots = Math.clamp(MainConfigFile.Menu.Menu_Rows.getOrDefault(), 1, 6) * 9;
        Set<Integer> usedSlots = new HashSet<>();
        for (String rewardId : rewards.getKeys(false)) {
            ConfigurationSection section = rewards.getConfigurationSection(rewardId);
            if (section == null) {
                Logger.warn("奖励 {} 的配置不是一个节点，已跳过", rewardId);
                continue;
            }
            try {
                RewardItem item = readReward(rewardId, section);
                if (item.getSlot() < 0 || item.getSlot() >= slots || !usedSlots.add(item.getSlot())) {
                    Logger.warn("奖励 {} 的槽位 {} 越界或重复，已跳过", rewardId, item.getSlot());
                    continue;
                }
                rewardItemList.add(item);
            } catch (IllegalArgumentException e) {
                Logger.warn("奖励 {} 的配置无效，已跳过：{}", rewardId, e.getMessage());
            }
        }
        Logger.debug("已加载 {} 个奖励", rewardItemList.size());
    }

    private RewardItem readReward(String rewardId, ConfigurationSection section) {
        LocalDateTime start = readDate(section.getString("start-date"), "start-date");
        LocalDateTime end = readDate(section.getString("end-date"), "end-date");
        if (start != null && end != null && start.isAfter(end)) {
            throw new IllegalArgumentException("开始时间晚于结束时间");
        }
        Map<RewardStatus, Consumer<Player>> actions = readActions(rewardId, section.getConfigurationSection("actions"));
        if (!actions.containsKey(RewardStatus.CAN_CLAIM)) {
            throw new IllegalArgumentException("缺少有效的 actions.on-claim 动作");
        }
        return new RewardItem(
                rewardId,
                section.getInt("slot"),
                RewardItem.Type.fromString(section.getString("type", "once")),
                start, end,
                Durations.parseSeconds(section.getString("need-online-time", "0")),
                readIcon(section.getConfigurationSection("icon")),
                readStatusTexts(section.getConfigurationSection("status-text")),
                actions
        );
    }

    private static LocalDateTime readDate(String text, String key) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim(), DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(key + " 格式错误：" + text + "，应为 yyyy-MM-dd HH:mm:ss", e);
        }
    }

    private static Map<RewardStatus, String> readStatusTexts(ConfigurationSection section) {
        Map<RewardStatus, String> texts = new EnumMap<>(RewardStatus.class);
        if (section == null) {
            return texts;
        }
        for (RewardStatus status : RewardStatus.values()) {
            String text = section.getString(status.statusTextKey());
            if (text != null && !text.isEmpty()) {
                texts.put(status, text);
            }
        }
        return texts;
    }

    private Map<RewardStatus, Consumer<Player>> readActions(String rewardId, ConfigurationSection section) {
        Map<RewardStatus, Consumer<Player>> actions = new EnumMap<>(RewardStatus.class);
        if (section == null) {
            return actions;
        }

        for (String key : section.getKeys(false)) {
            RewardStatus status = RewardStatus.byActionKey(key);
            if (status == null) {
                Logger.warn("奖励 {} 配置了未知的动作 {}，已忽略", rewardId, key);
                continue;
            }
            Consumer<Player> action = rewardActions.compile(rewardId + "." + key, section.getStringList(key));
            if (action != null) {
                actions.put(status, action);
            }
        }
        return actions;
    }

    private static RewardIcon readIcon(ConfigurationSection section) {
        if (section == null) {
            return new RewardIcon(Material.STONE, 1, "", List.of(), Map.of(), Set.of());
        }

        String materialName = section.getString("material", "STONE");
        Material material = Material.matchMaterial(materialName);
        if (material == null || !material.isItem()) {
            Logger.warn("无效的图标材质 {}，已回退为 STONE", materialName);
            material = Material.STONE;
        }

        return new RewardIcon(
                material,
                Math.max(1, section.getInt("amount", 1)),
                section.getString("name", ""),
                section.getStringList("lore"),
                readEnchantments(section.getStringList("enchantments")),
                readFlags(section.getString("flags", ""))
        );
    }

    private static Map<Enchantment, Integer> readEnchantments(List<String> entries) {
        Map<Enchantment, Integer> enchantments = new HashMap<>();
        for (String entry : entries) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String[] parts = entry.split(":");
            if (parts.length != 2) {
                Logger.warn("附魔配置格式错误：{}，应为 附魔名:等级", entry);
                continue;
            }
            Enchantment enchantment = RegistryAccess.registryAccess()
                    .getRegistry(RegistryKey.ENCHANTMENT)
                    .get(NamespacedKey.minecraft(parts[0].toLowerCase(Locale.ROOT)));
            if (enchantment == null) {
                Logger.warn("未知的附魔：{}", parts[0]);
                continue;
            }
            try {
                enchantments.put(enchantment, Integer.parseInt(parts[1].trim()));
            } catch (NumberFormatException e) {
                Logger.warn("附魔等级格式错误：{}", entry);
            }
        }
        return enchantments;
    }

    private static Set<ItemFlag> readFlags(String text) {
        Set<ItemFlag> flags = new HashSet<>();
        if (text.isBlank()) {
            return flags;
        }
        for (String name : text.split(",")) {
            String trimmed = name.trim().toUpperCase(Locale.ROOT);
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                flags.add(ItemFlag.valueOf(trimmed));
            } catch (IllegalArgumentException e) {
                Logger.warn("未知的 ItemFlag：{}", trimmed);
            }
        }
        return flags;
    }
}
