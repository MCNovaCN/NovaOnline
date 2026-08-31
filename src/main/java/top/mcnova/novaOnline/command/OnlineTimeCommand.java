package top.mcnova.novaOnline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Durations;
import top.mcnova.novaOnline.util.Logger;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static top.mcnova.novaOnline.util.Components.mm;

public class OnlineTimeCommand {

    private final PlayerDataManager playerDataManager;

    public OnlineTimeCommand(Main plugin) {
        this.playerDataManager = plugin.getPlayerDataManager();

        LiteralCommandNode<CommandSourceStack> command = Commands.literal(MainConfigFile.Commands.Show_Online_Time.getFirst())
                .executes(ctx -> {
                    CommandSender sender = ctx.getSource().getSender();
                    if (sender instanceof Player player) {
                        show(sender, player, true);
                    } else {
                        sender.sendMessage(mm("<red>你必须是一名玩家才能查询自己的在线时间"));
                    }
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.argument("target", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            Bukkit.getOnlinePlayers().forEach(player -> builder.suggest(player.getName()));
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                            showByName(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "target"));
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();

        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands ->
                commands.registrar().register(command, "查看自己/指定玩家的在线时间",
                        MainConfigFile.Commands.Show_Online_Time.get()));
    }

    private void showByName(CommandSender sender, String playerName) {
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(playerName);
        if (target == null) {
            sender.sendMessage(mm("<red>玩家不存在"));
            return;
        }
        show(sender, target, false);
    }

    private void show(CommandSender sender, OfflinePlayer target, boolean self) {
        UUID uuid = target.getUniqueId();
        CompletableFuture<Long> daily = playerDataManager.getDailyPlayTime(uuid);
        CompletableFuture<Long> weekly = playerDataManager.getWeeklyPlayTime(uuid);
        CompletableFuture<Long> monthly = playerDataManager.getMonthlyPlayTime(uuid);
        CompletableFuture<Long> yearly = playerDataManager.getYearlyPlayTime(uuid);
        CompletableFuture<Long> total = playerDataManager.getTotalPlayTime(uuid);

        CompletableFuture.allOf(daily, weekly, monthly, yearly, total)
                .thenRun(() -> {
                    sender.sendMessage(mm(self
                            ? "<yellow>===== 你的在线时间统计 ====="
                            : "<yellow>===== " + target.getName() + " 的在线时间统计 ====="));
                    sender.sendMessage(mm("<gold>今日：" + Durations.format(daily.join())));
                    sender.sendMessage(mm("<green>本周：" + Durations.format(weekly.join())));
                    sender.sendMessage(mm("<aqua>本月：" + Durations.format(monthly.join())));
                    sender.sendMessage(mm("<red>本年：" + Durations.format(yearly.join())));
                    sender.sendMessage(mm("<yellow>总时长：" + Durations.format(total.join())));
                })
                .exceptionally(e -> {
                    Logger.error("查询玩家 {} 的在线时间失败", target.getName(), e);
                    sender.sendMessage(mm("<red>查询在线时间失败"));
                    return null;
                });
    }
}
