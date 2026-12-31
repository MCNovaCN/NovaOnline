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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class PlaytimePermissionService {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private final Set<UUID> checkingPlayers = new HashSet<>();

    private final Executor mainThread;
    private LuckPermsBridge bridge;
    private BukkitTask checkTask;

    public PlaytimePermissionService(Main plugin) {
        this.plugin = plugin;
        this.mainThread = Bukkit.getScheduler().getMainThreadExecutor(plugin);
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
        if (Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            bridge = LuckPermsBridge.connect(mainThread);
        }
        if (bridge == null) {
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
        bridge = null;
    }

    public void checkOnlinePlayers() {
        Bukkit.getOnlinePlayers().forEach(this::checkAndGrant);
    }

    public void checkAndGrant(Player player) {
        PlaytimePermissionsFile config = getConfig();
        List<PlaytimePermissionRule> rules = config.getRules();
        if (!config.isEnabled() || bridge == null || rules.isEmpty()) {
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

        BukkitTask currentTask = checkTask;
        boolean notify = config.isNotifyPlayer();
        playtimeFuture.thenComposeAsync(seconds -> {
            if (checkTask != currentTask || !player.isOnline()) {
                return CompletableFuture.completedFuture(null);
            }
            return grantEligiblePermissions(player, seconds, rules, notify, currentTask);
        }, mainThread).whenCompleteAsync((ignored, throwable) -> {
            if (currentTask == checkTask) {
                checkingPlayers.remove(uuid);
            }
            if (throwable != null) {
                Logger.error("检查玩家 {} 的在线时长权限失败", playerName, throwable);
            }
        }, mainThread);
    }

    private CompletableFuture<Void> grantEligiblePermissions(Player player, long totalPlaytime,
            List<PlaytimePermissionRule> rules, boolean notifyPlayer, BukkitTask currentTask) {
        List<String> permissions = rules.stream()
                .filter(rule -> totalPlaytime >= rule.needOnlineTime())
                .flatMap(rule -> rule.permissions().stream())
                .distinct()
                .toList();

        if (permissions.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        return bridge.grant(player, permissions, notifyPlayer, () -> checkTask == currentTask);
    }

    // JVM 可能在校验方法时就解析 Node 等类型。只有检测到插件后才加载这个类。
    private record LuckPermsBridge(LuckPerms luckPerms, Executor mainThread) {
        static LuckPermsBridge connect(Executor mainThread) {
            RegisteredServiceProvider<LuckPerms> provider = Bukkit.getServicesManager().getRegistration(LuckPerms.class);
            return provider == null ? null : new LuckPermsBridge(provider.getProvider(), mainThread);
        }

        CompletableFuture<Void> grant(Player player, List<String> permissions, boolean notifyPlayer,
                                      java.util.function.BooleanSupplier current) {
            return luckPerms.getUserManager().loadUser(player.getUniqueId()).thenComposeAsync(user -> {
                if (!current.getAsBoolean() || !player.isOnline()) {
                    return CompletableFuture.completedFuture(null);
                }
                return grantPermissions(user, player, permissions, notifyPlayer);
            }, mainThread);
        }

        private CompletableFuture<Void> grantPermissions(User user, Player player, List<String> permissions, boolean notifyPlayer) {
            List<String> added = new ArrayList<>();
            for (String permission : permissions) {
                if (user.getCachedData().getPermissionData().checkPermission(permission).asBoolean()) {
                    continue;
                }
                Node node = Node.builder(permission).value(true).build();
                if (user.data().add(node).wasSuccessful()) {
                    added.add(permission);
                }
            }

            if (added.isEmpty()) {
                return CompletableFuture.completedFuture(null);
            }
            return luckPerms.getUserManager().saveUser(user).thenRunAsync(() -> {
                for (String permission : added) {
                    Logger.info("<green>已给予玩家 <gold>{}<green> 在线时长权限：<gold>{}", player.getName(), permission);
                    if (notifyPlayer && player.isOnline()) {
                        Messages.PlaytimePermissionGranted.send(player, Placeholder.unparsed("permission", permission));
                    }
                }
            }, mainThread);
        }
    }

    private PlaytimePermissionsFile getConfig() {
        return plugin.getConfigManager().getPlaytimePermissionsFile();
    }
}
