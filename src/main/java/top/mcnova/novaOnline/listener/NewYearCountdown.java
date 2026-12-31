package top.mcnova.novaOnline.listener;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static top.mcnova.novaOnline.util.Components.mm;

/**
 * 用 BossBar 展示距离下一个新年的倒计时，由 config.yml 的 enable-new-year-countdown 控制。
 */
public class NewYearCountdown implements Listener {

    private static final BossBar.Color[] COLORS = BossBar.Color.values();

    private final Main plugin;
    private final Map<UUID, Countdown> tasks = new HashMap<>();

    public NewYearCountdown(Main plugin) {
        this.plugin = plugin;
    }

    private record Countdown(Player player, BossBar bar, BukkitTask task) {}

    public void reload() {
        stop();
        if (MainConfigFile.Enable_New_Year_Countdown.getOrDefault()) {
            Bukkit.getOnlinePlayers().forEach(this::start);
        }
    }

    public void stop() {
        for (UUID uuid : List.copyOf(tasks.keySet())) {
            cancel(uuid);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (MainConfigFile.Enable_New_Year_Countdown.getOrDefault()) {
            start(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer().getUniqueId());
    }

    private void start(Player player) {
        cancel(player.getUniqueId());
        LocalDateTime newYear = LocalDate.now().plusYears(1).withDayOfYear(1).atStartOfDay();
        BossBar bossBar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        player.showBossBar(bossBar);

        BukkitTask task = Bukkit.getScheduler()
                .runTaskTimer(plugin, () -> tick(player, bossBar, newYear), 0L, 20L);
        tasks.put(player.getUniqueId(), new Countdown(player, bossBar, task));
    }

    private void cancel(UUID uuid) {
        Countdown countdown = tasks.remove(uuid);
        if (countdown != null) {
            countdown.task.cancel();
            countdown.player.hideBossBar(countdown.bar);
        }
    }

    private void tick(Player player, BossBar bossBar, LocalDateTime newYear) {
        if (!player.isOnline()) {
            cancel(player.getUniqueId());
            return;
        }

        Duration remaining = remainingUntil(LocalDateTime.now(), newYear);
        if (remaining.isZero()) {
            showCountdownTitle(player, newYear.getYear(), 0);
            cancel(player.getUniqueId());
            return;
        }
        bossBar.name(mm(describe(player.getName(), newYear.getYear(), remaining)));
        bossBar.progress(progressOf(remaining));
        bossBar.overlay(overlayOf(remaining));
        bossBar.color(COLORS[ThreadLocalRandom.current().nextInt(COLORS.length)]);

        if (remaining.toSeconds() <= 10) {
            showCountdownTitle(player, newYear.getYear(), remaining.toSecondsPart());
        }
    }

    static Duration remainingUntil(LocalDateTime now, LocalDateTime target) {
        return now.isBefore(target) ? Duration.between(now.withNano(0), target) : Duration.ZERO;
    }

    static String describe(String name, int year, Duration remaining) {
        long hours = remaining.toHours() % 24;
        long minutes = remaining.toMinutesPart();
        long seconds = remaining.toSecondsPart();
        String greeting = "<yellow>你好 <white>%s <aqua>距离 <gold>%d <aqua>年还有".formatted(name, year);
        if (remaining.toDays() > 0) {
            greeting += " <gold>" + remaining.toDays() + " <aqua>天";
        }

        if (remaining.toHours() >= 1) {
            return greeting + " <#e67e22>%d <aqua>小时 <#d35400>%d <aqua>分钟 <#e74c3c>%d <aqua>秒"
                    .formatted(hours, minutes, seconds);
        }
        if (minutes >= 1) {
            return greeting + " <#d35400>%d <aqua>分钟 <#e74c3c>%d <aqua>秒".formatted(minutes, seconds);
        }
        return greeting + " <#e74c3c>%d <aqua>秒".formatted(seconds);
    }

    private static float progressOf(Duration remaining) {
        long totalHours = remaining.toHours();
        if (totalHours >= 1) {
            return (float) Math.min(totalHours / 6.0, 1.0);
        }
        if (remaining.toMinutesPart() >= 1) {
            return remaining.toMinutesPart() / 60.0f;
        }
        long seconds = remaining.toSecondsPart();
        return seconds > 10 ? seconds / 60.0f : seconds / 10.0f;
    }

    private static BossBar.Overlay overlayOf(Duration remaining) {
        if (remaining.toHours() >= 1) {
            return BossBar.Overlay.NOTCHED_6;
        }
        if (remaining.toSeconds() <= 10) {
            return BossBar.Overlay.NOTCHED_10;
        }
        return BossBar.Overlay.PROGRESS;
    }

    private static void showCountdownTitle(Player player, int year, int seconds) {
        Title.Times times = Title.Times.times(
                Duration.ofMillis(250), Duration.ofMillis(500), Duration.ofMillis(250));
        if (seconds == 0) {
            player.showTitle(Title.title(mm("<red>新年快乐！"), mm("<gold>" + year + "<aqua>年到了！"), times));
        } else {
            player.showTitle(Title.title(mm("<red>" + seconds), mm("<aqua>距离 <gold>" + year + " <aqua>年还有"), times));
        }
    }
}
