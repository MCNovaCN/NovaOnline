package top.mcnova.novaOnline.storage.file;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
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
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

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

        RewardItem testRewardItem = new RewardItem("daily-10", 20, RewardItem.Type.Daily, 0, null, null, 10 * 60,
                new ItemBuilder(Material.COPPER_INGOT).displayName(mm("<green><!i>在线10分钟奖励")).lore(mm("<aqua><!i>奖品：<gold>100 繁星碎片"), Component.empty(), mm("<green><!i>点击领取！")).unbreakable(true).addEnchantment(Enchantment.UNBREAKING, 1).hideFlags().build(),
                new ItemBuilder(Material.COPPER_INGOT).displayName(mm("<green><!i>在线10分钟奖励")).lore(mm("<aqua><!i>奖品：<gold>100 繁星碎片"), Component.empty(), mm("<red><!i>未满足领取条件！")).build(),
                new ItemBuilder(Material.COPPER_INGOT).displayName(mm("<green><!i>在线10分钟奖励")).lore(mm("<aqua><!i>奖品：<gold>100 繁星碎片"), Component.empty(), mm("<red><!i>你已经领取过该奖励了！")).build(),
                null, null,
                (p) -> {
                    p.give(new ItemBuilder(Material.DIAMOND).amount(3).build());
                    p.sendMessage(mm("<green>你获得了3个钻石"));
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1, 1);
                    Main.getToastUtil().showToast(p, Material.DIAMOND, "&a在线100分钟", ToastUtil.Style.CHALLENGE);
                },
                (p) -> {
                    p.sendMessage(mm("<red>你还未满足领取改奖励的条件！"));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1, 1);
                },
                (p) -> {
                    p.sendMessage(mm("<green>你已领取过该奖励了！"));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1, 1);
                }, null, null);


//        saveRewardItem(testRewardItem);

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

        Date startDate = null;
        Date endDate = null;
        String startDateText = section.getString("startDate");
        String endDateText = section.getString("endDate");
        if (startDateText != null || endDateText != null) {
            try {
                startDate = sdf.parse(startDateText);
                endDate = sdf.parse(endDateText);
            } catch (ParseException e) {
                e.printStackTrace();
            }
        }

        rewardItemList.add(new RewardItem(
                rewardId, section.getInt("slot"),
                RewardItem.Type.fromString(section.getString("type")),
                section.getInt("limit"),
                startDate, endDate,
                section.getLong("needTime"),
                section.getItemStack("canRewardItem"),
                section.getItemStack("cantRewardItem"),
                section.getItemStack("alreadyRewardedItem"),
                section.getItemStack("notStartedItem"),
                section.getItemStack("endedItem"),
                player -> section.getStringList("canRewardAction").forEach(action -> doAction(player, action)),
                player -> section.getStringList("cantRewardAction").forEach(action -> doAction(player, action)),
                player -> section.getStringList("alreadyRewardedAction").forEach(action -> doAction(player, action)),
                player -> section.getStringList("notStartedAction").forEach(action -> doAction(player, action)),
                player -> section.getStringList("endedAction").forEach(action -> doAction(player, action))
        ));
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
                String soundName = ss[0];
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

    public List<RewardItem> getRewardItemList() {
        return rewardItemList;
    }

    public void saveRewardItem(RewardItem rewardItem) {
        config.set("rewards." + rewardItem.getRewardId() + ".slot", rewardItem.getSlot());
        config.set("rewards." + rewardItem.getRewardId() + ".type", rewardItem.getType().toString());
        config.set("rewards." + rewardItem.getRewardId() + ".needTime", rewardItem.getNeedTime());
        config.set("rewards." + rewardItem.getRewardId() + ".canRewardItem", rewardItem.getCanRewardItem());
        config.set("rewards." + rewardItem.getRewardId() + ".cantRewardItem", rewardItem.getCantRewardItem());
        config.set("rewards." + rewardItem.getRewardId() + ".alreadyRewardedItem", rewardItem.getAlreadyRewardedItem());
        save();
    }

}