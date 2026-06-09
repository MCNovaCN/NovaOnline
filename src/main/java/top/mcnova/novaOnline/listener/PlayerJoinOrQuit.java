package top.mcnova.novaOnline.listener;

import fr.xephi.authme.events.LoginEvent;
import net.kyori.adventure.title.Title;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static top.mcnova.novaOnline.util.Components.mm;

public class PlayerJoinOrQuit implements Listener {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private final Map<UUID, BossBar> playerBossBars = new HashMap<>();

    public PlayerJoinOrQuit(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        playerDataManager.updatePlayerIp(player);

        playerDataManager.recordLogout(uuid)
                .thenCompose(v -> {
                    if (!player.isOnline()) {
                        return CompletableFuture.completedFuture(null);
                    }
                    return playerDataManager.recordLogin(player);
                })
                .thenCompose(v -> {
                    if (!player.isOnline()) {
                        return CompletableFuture.completedFuture(0L);
                    }
                    return playerDataManager.refreshTotalPlayTimeCache(player);
                })
                .thenRun(() -> {
                    if (player.isOnline()) {
                        plugin.getPlaytimePermissionService().checkAndGrant(player);
                    }
                })
                .exceptionally(e -> {
                    Logger.error("记录玩家登录状态失败: " + e.getMessage(), e);
                    return null;
                });

        if (MainConfigFile.Enable_New_Year_Countdown.get()) {
            // 显示 BossBar 倒计时
            showNewYearCountdown(player);
        }
        // 在玩家进入服务器时展示一个bossbar，显示距离2026年还有多少小时多少分钟多少秒
//        BossBar bossBar = plugin.getServer().createBossBar("距离2026年还有", BarColor.RED, BarStyle.SOLID);
//        bossBar.setTitle("距离2026年还有");
//        bossBar.setProgress(1);
//        bossBar.addPlayer(player);
//        bossBar.setVisible(true);
//        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
//            bossBar.setVisible(false);
//            bossBar.removeAll();
//        }, 20 * 60 * 60 * 24 * 365);

//      Logger.debug("address: {} address.toString: {} getHostName: {} getHostString: {}",player.getAddress().toString(),player.getAddress().getAddress().toString(),player.getAddress().getHostName(),player.getAddress().getHostString());
    }

    private void showNewYearCountdown(Player player) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime newYear = LocalDateTime.of(Year.now().getValue() + 1, 1, 1, 0, 0, 0);

        BossBar bossBar = BossBar.bossBar(mm("距离" + newYear.getYear() + "年还有 00:00:00"), 1, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
//        BossBar bossBar = plugin.getServer().createBossBar("距离" + newYear.getYear() + "年还有 00:00:00", BarColor.YELLOW, BarStyle.SOLID);
        bossBar.addViewer(player);
        player.showBossBar(bossBar);
        playerBossBars.put(player.getUniqueId(), bossBar);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    bossBar.removeViewer(player);
                    playerBossBars.remove(player.getUniqueId());
                    cancel();
                    return;
                }

                LocalDateTime currentNow = LocalDateTime.now();
                if (currentNow.isAfter(newYear)) {
                    bossBar.name(mm(String.format("<yellow>现在是 <gold>%d年%d月%d日 <aqua>%d:%d:%d",
                            currentNow.getYear(),
                            currentNow.getMonthValue(),
                            currentNow.getDayOfMonth(),
                            currentNow.getHour(),
                            currentNow.getMinute(),
                            currentNow.getSecond())));
                    bossBar.progress(1);
                    bossBar.color(BossBar.Color.RED);
                    return;
                }

                Duration duration = Duration.between(currentNow, newYear);
                long totalHours = duration.toHours();
                long hours = totalHours % 24;
                long minutes = duration.toMinutesPart();
                long seconds = duration.toSecondsPart();

                // 更新标题
                String title;
                if (totalHours >= 1) {
                    // 超过1小时：显示小时、分钟、秒
                    title = String.format("<yellow>你好 <white>%s <aqua>距离 <gold>%d <aqua>年还有 <#e67e22>%d <aqua>小时 <#d35400>%d <aqua>分钟 <#e74c3c>%d <aqua>秒",
                            player.getName(), newYear.getYear(), hours, minutes, seconds);
                } else if (minutes >= 1) {
                    // 不到1小时但超过1分钟：显示分钟、秒
                    title = String.format("<yellow>你好 <white>%s <aqua>距离 <gold>%d <aqua>年还有 <#d35400>%d <aqua>分钟 <#e74c3c>%d <aqua>秒",
                            player.getName(), newYear.getYear(), minutes, seconds);
                } else {
                    // 不到1分钟：只显示秒
                    title = String.format("<yellow>你好 <white>%s <aqua>距离 <gold>%d <aqua>年还有 <#e74c3c>%d <aqua>秒",
                            player.getName(), newYear.getYear(), seconds);
                }
                bossBar.name(mm(title));

                // 更新进度条
                double progress;
                BossBar.Overlay overlay = BossBar.Overlay.PROGRESS;
                if (totalHours >= 1) {
                    // 超过1小时：显示剩余小时数/6（最大6小时为满）
                    progress = Math.min(totalHours / 6.0, 1.0);
                    overlay = BossBar.Overlay.NOTCHED_6;
                } else if (minutes >= 1) {
                    // 不到1小时但超过1分钟：显示剩余分钟数/60
                    progress = minutes / 60.0;
//                    bossBar.setColor(BarColor.BLUE);
                } else if (seconds >= 10) {
                    // 不到1分钟：显示剩余秒数/60
                    progress = seconds / 60.0;
//                    bossBar.setColor(BarColor.GREEN);
                } else {
                    // 不到10秒：显示剩余秒数/10
                    progress = seconds / 10.0;
//                    bossBar.setColor(BarColor.PURPLE);
                    if (seconds == 0) {
                        player.showTitle(Title.title(mm("<red>新年快乐！"), mm("<gold>" + newYear.getYear() + "<aqua>年到了！"), 5, 10, 5));
                    } else {
                        player.showTitle(Title.title(mm("<red>" + seconds), mm("<aqua>距离 <gold>" + newYear.getYear() + " <aqua>年还有"), 5, 10, 5));
                    }
                    overlay = BossBar.Overlay.NOTCHED_10;
                }
                bossBar.progress((float) progress);
                bossBar.overlay(overlay);

                // 随机颜色
                BossBar.Color[] colors = BossBar.Color.values();
                BossBar.Color randomColor = colors[(int) (Math.random() * colors.length)];
                bossBar.color(randomColor);
            }
        }.runTaskTimer(plugin, 0L, 20L); // 每秒更新一次
    }

//    @EventHandler
//    public void onLogin(LoginEvent event) {
//        Player player = event.getPlayer();
//        playerDataManager.isPlayerOnline(player).thenAccept(isOnline -> {
//            if (!isOnline) {
//                playerDataManager.recordLogin(player);
//            }
//            // 缓存玩家总在线时长
//            playerDataManager.refreshTotalPlayTimeCache(player);
//        });
//    }


    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        playerDataManager.recordLogout(player);

        // 移除玩家的 BossBar
        BossBar bossBar = playerBossBars.remove(player.getUniqueId());
        if (bossBar != null) {
            player.hideBossBar(bossBar);
        }
    }

    @EventHandler
    public void onKick(PlayerKickEvent event) {
        Player player = event.getPlayer();
        playerDataManager.recordLogout(player);

        // 移除玩家的 BossBar
        BossBar bossBar = playerBossBars.remove(player.getUniqueId());
        if (bossBar != null) {
            player.hideBossBar(bossBar);
        }
    }

//    @EventHandler
//    public void onDisable(PluginDisableEvent event) {
//    TODO：有任何插件被关闭都会触发这个事件，不是本插件被关闭才会触发，如果要监听本插件被关闭，应该用主类的onDisable()方法！切记！不要酿成大祸了！

//        // 记录所有在线玩家的退出时间
//        for(Player player : Bukkit.getOnlinePlayers()) {
//            plugin.getPlayerDataManager().recordLogout(player);
//        }
//    }

}
