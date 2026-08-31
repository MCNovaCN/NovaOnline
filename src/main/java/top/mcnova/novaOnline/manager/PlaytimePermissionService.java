package top.mcnova.novaOnline.manager;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.scheduler.BukkitTask;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.PlaytimePermissionsFile;
import top.mcnova.novaOnline.storage.file.PlaytimePermissionsFile.PlaytimePermissionRule;
import top.mcnova.novaOnline.util.Logger;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class PlaytimePermissionService {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private final Set<UUID> checkingPlayers = ConcurrentHashMap.newKeySet();

    private LuckPerms luckPerms;
    private BukkitTask checkTask;

    public PlaytimePermissionService(Main plugin) {
        this.plugin = plugin;
        this.playerDataManager = plugin.getPlayerDataManager();
    }

    public void start() {
        reload();
    }

    public void reload() {
        stop();
        PlaytimePermissionsFile config = getConfig();
        if (!config.isEnabled()) {
            Logger.info("<yellow>在线时长权限功能已关闭");
            return;
        }
        if (config.getRules().isEmpty()) {
            Logger.warn("在线时长权限功能已开启，但没有有效规则");
            return;
        }
        if (!loadLuckPerms()) {
            Logger.warn("在线时长权限功能需要 LuckPerms，但当前服务器未检测到 LuckPerms");
            return;
        }

        long intervalTicks = Math.max(20L, config.getCheckIntervalSeconds() * 20L);
        checkTask = Bukkit.getScheduler().runTaskTimer(plugin, this::checkOnlinePlayers, intervalTicks, intervalTicks);
        checkOnlinePlayers();
        Logger.info("<green>在线时长权限功能已开启，检查间隔：<gold>{}<green> 秒", config.getCheckIntervalSeconds());
    }

    public void stop() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        checkingPlayers.clear();
    }

    public void checkOnlinePlayers() {
        Bukkit.getOnlinePlayers().forEach(this::checkAndGrant);
    }

    public void checkAndGrant(Player player) {
        PlaytimePermissionsFile config = getConfig();
        List<PlaytimePermissionRule> rules = config.getRules();
        if (!config.isEnabled() || luckPerms == null || rules.isEmpty()) {
            return;
        }

        UUID uuid = player.getUniqueId();
        String playerName = player.getName();
        if (!checkingPlayers.add(uuid)) {
            return;
        }

        CompletableFuture<Long> playtimeFuture = playerDataManager.isTotalPlayTimeCached(uuid)
                ? CompletableFuture.completedFuture(playerDataManager.getCachedTotalPlayTime(uuid))
                : playerDataManager.refreshTotalPlayTimeCache(player);

        playtimeFuture
                .thenCompose(totalPlaytime -> grantEligiblePermissions(uuid, playerName, totalPlaytime, rules, config.isNotifyPlayer()))
                .whenComplete((ignored, throwable) -> {
                    checkingPlayers.remove(uuid);
                    if (throwable != null) {
                        Logger.error("检查玩家 {} 的在线时长权限失败", playerName, throwable);
                    }
                });
    }

    private CompletableFuture<Void> grantEligiblePermissions(UUID uuid, String playerName, long totalPlaytime,
                                                             List<PlaytimePermissionRule> rules, boolean notifyPlayer) {
        List<String> permissions = rules.stream()
                .filter(rule -> totalPlaytime >= rule.needOnlineTime())
                .flatMap(rule -> rule.permissions().stream())
                .distinct()
                .toList();

        if (permissions.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        return luckPerms.getUserManager().loadUser(uuid).thenCompose(user -> grantPermissions(user, playerName, permissions, notifyPlayer));
    }

    private CompletableFuture<Void> grantPermissions(User user, String playerName, List<String> permissions, boolean notifyPlayer) {
        boolean changed = false;
        for (String permission : permissions) {
            if (user.getCachedData().getPermissionData().checkPermission(permission).asBoolean()) {
                continue;
            }
            Node node = Node.builder(permission).value(true).build();
            if (user.data().add(node).wasSuccessful()) {
                changed = true;
                Logger.info("<green>已给予玩家 <gold>{}<green> 在线时长权限：<gold>{}", playerName, permission);
                if (notifyPlayer) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player player = Bukkit.getPlayer(user.getUniqueId());
                        if (player != null && player.isOnline()) {
                            Messages.PlaytimePermissionGranted.send(player, Placeholder.unparsed("permission", permission));
                        }
                    });
                }
            }
        }

        if (!changed) {
            return CompletableFuture.completedFuture(null);
        }
        return luckPerms.getUserManager().saveUser(user);
    }

    private boolean loadLuckPerms() {
        RegisteredServiceProvider<LuckPerms> provider = Bukkit.getServicesManager().getRegistration(LuckPerms.class);
        if (provider == null) {
            luckPerms = null;
            return false;
        }
        luckPerms = provider.getProvider();
        return true;
    }

    private PlaytimePermissionsFile getConfig() {
        return plugin.getConfigManager().getPlaytimePermissionsFile();
    }
}
