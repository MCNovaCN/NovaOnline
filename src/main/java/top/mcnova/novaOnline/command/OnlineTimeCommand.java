package top.mcnova.novaOnline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemType;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static top.mcnova.novaOnline.util.Components.mm;

public class OnlineTimeCommand {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;

    public OnlineTimeCommand(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();

        LiteralCommandNode<CommandSourceStack> command = Commands.literal(MainConfigFile.Commands.Show_Online_Time.getFirst())
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player player)) {
                        ctx.getSource().getSender().sendMessage(mm("<red>你必须是一名玩家才能查询自己的在线时间"));
                        return Command.SINGLE_SUCCESS;
                    }
                    showOnlineTimeStat(player, player, true);
                    return Command.SINGLE_SUCCESS;
                }).then(Commands.argument("target", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
//                            Bukkit.matchPlayer(ctx.getInput()).forEach(player -> builder.suggest(player.getName()));
                            Bukkit.getOnlinePlayers().forEach(player -> builder.suggest(player.getName()));
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                                    CommandSender sender = ctx.getSource().getSender();
                                    showOnlineTimeStat(sender, StringArgumentType.getString(ctx, "target"));
                                    return Command.SINGLE_SUCCESS;
                                }
                        )).build();

        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands -> {
            // register your commands here ...
            commands.registrar().register(command, "查看自己/指定玩家的在线时间", MainConfigFile.Commands.Show_Online_Time.get());
        });
    }

    private void showOnlineTimeStat(CommandSender sender, String playerName) {
        OfflinePlayer player = Bukkit.getOfflinePlayerIfCached(playerName);
        if (player == null) {
            sender.sendMessage(mm("<red>玩家不存在"));
            return;
        }
        showOnlineTimeStat(sender, player, false);
    }

    private void showOnlineTimeStat(CommandSender sender, OfflinePlayer target, boolean self) {
        UUID uuid = target.getUniqueId();
        long startTime = System.currentTimeMillis(); // 记录开始时间

        // 1. 并行查询所有时间范围
//        CompletableFuture<Long> oldDailyFuture = playerDataManager.getOldDailyPlayTime(uuid);
        CompletableFuture<Long> dailyFuture = playerDataManager.getDailyPlayTime(uuid);
        CompletableFuture<Long> weeklyFuture = playerDataManager.getWeeklyPlayTime(uuid);
        CompletableFuture<Long> monthlyFuture = playerDataManager.getMonthlyPlayTime(uuid);
        CompletableFuture<Long> yearlyFuture = playerDataManager.getYearlyPlayTime(uuid);
        CompletableFuture<Long> totalFuture = playerDataManager.getTotalPlayTime(uuid);

        // 2. 等待所有查询完成
        CompletableFuture.allOf(dailyFuture, weeklyFuture, monthlyFuture, yearlyFuture, totalFuture).thenRun(() ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    sender.sendMessage(self ? "§e===== 你的在线时间统计 =====" : "§e===== " + target.getName() + " 的在线时间统计 =====");
//            sender.sendMessage("§a老的今日: " + playerDataManager.formatDuration(oldDailyFuture.join()));
                    sender.sendMessage("§6今日:" + playerDataManager.formatDuration(dailyFuture.join()));
                    sender.sendMessage("§a本周:" + playerDataManager.formatDuration(weeklyFuture.join()));
                    sender.sendMessage("§b本月:" + playerDataManager.formatDuration(monthlyFuture.join()));
                    sender.sendMessage("§c本年:" + playerDataManager.formatDuration(yearlyFuture.join()));
                    sender.sendMessage("§e总时长:" + playerDataManager.formatDuration(totalFuture.join()));

                    long queryTime = System.currentTimeMillis() - startTime; // 计算耗时
                    Logger.debug("SQL查询耗时: " + queryTime + "ms");
                })).exceptionally(e -> {
            Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(mm("<red>查询在线时间失败")));
            plugin.getSLF4JLogger().error("查询在线时间失败", e);
            return null;
        });
    }

}
