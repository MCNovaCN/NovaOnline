package top.mcnova.novaOnline.storage.file;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcnova.novaOnline.storage.base.BaseYamlConfig;
import top.mcnova.novaOnline.util.Durations;
import top.mcnova.novaOnline.util.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class PlaytimePermissionsFile extends BaseYamlConfig {

    private boolean enabled;
    private int checkIntervalSeconds;
    private boolean notifyPlayer;
    private final List<PlaytimePermissionRule> rules = new ArrayList<>();

    public PlaytimePermissionsFile(JavaPlugin plugin) {
        super(plugin, "playtime-permissions");
    }

    @Override
    public void load() {
        super.load();
        rules.clear();

        enabled = config.getBoolean("enabled", true);
        checkIntervalSeconds = Math.max(1, config.getInt("check-interval-seconds", 60));
        notifyPlayer = config.getBoolean("notify-player", true);

        ConfigurationSection rulesSection = config.getConfigurationSection("rules");
        if (rulesSection == null) {
            Logger.warn("在线时长权限配置中没有 rules 节点");
            return;
        }

        for (String ruleId : rulesSection.getKeys(false)) {
            ConfigurationSection ruleSection = rulesSection.getConfigurationSection(ruleId);
            if (ruleSection == null) {
                continue;
            }

            String timeText = ruleSection.getString("need-online-time", "0");
            long needOnlineTime;
            try {
                needOnlineTime = Durations.parseSeconds(timeText);
            } catch (IllegalArgumentException e) {
                Logger.warn("在线时长权限规则 {} 的 need-online-time 无效: {}", ruleId, timeText);
                continue;
            }
            List<String> permissions = ruleSection.getStringList("permissions").stream()
                    .filter(permission -> permission != null && !permission.isBlank())
                    .map(String::trim)
                    .toList();

            if (needOnlineTime <= 0) {
                Logger.warn("在线时长权限规则 {} 的 need-online-time 无效: {}", ruleId, timeText);
                continue;
            }
            if (permissions.isEmpty()) {
                Logger.warn("在线时长权限规则 {} 没有配置 permissions", ruleId);
                continue;
            }

            rules.add(new PlaytimePermissionRule(ruleId, needOnlineTime, permissions));
        }

        rules.sort(Comparator.comparingLong(PlaytimePermissionRule::needOnlineTime));
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getCheckIntervalSeconds() {
        return checkIntervalSeconds;
    }

    public boolean isNotifyPlayer() {
        return notifyPlayer;
    }

    public List<PlaytimePermissionRule> getRules() {
        return List.copyOf(rules);
    }

    public record PlaytimePermissionRule(String id, long needOnlineTime, List<String> permissions) {
        public PlaytimePermissionRule {
            permissions = List.copyOf(permissions);
        }
    }
}
