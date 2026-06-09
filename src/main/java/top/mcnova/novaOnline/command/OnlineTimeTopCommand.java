package top.mcnova.novaOnline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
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
import top.mcnova.novaOnline.menu.RewardMenu;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

public class OnlineTimeTopCommand {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;

    public OnlineTimeTopCommand(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();

        LiteralCommandNode<CommandSourceStack> command = Commands.literal(MainConfigFile.Commands.Show_Online_Time_Top.getFirst())
                .executes(ctx -> {
                    showOnlineTimeTop(ctx, 10, PlayerDataManager.TimeRange.TOTAL);
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.argument("limit", IntegerArgumentType.integer(1))
                        .executes(ctx -> {
                            int limit = IntegerArgumentType.getInteger(ctx, "limit");
                            showOnlineTimeTop(ctx, limit, PlayerDataManager.TimeRange.TOTAL);
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.literal("daily")
                                .executes(ctx -> {
                                    int limit = IntegerArgumentType.getInteger(ctx, "limit");
                                    showOnlineTimeTop(ctx, limit, PlayerDataManager.TimeRange.DAILY);
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(Commands.argument("year", IntegerArgumentType.integer(1970))
                                        .then(Commands.argument("month", IntegerArgumentType.integer(1, 12))
                                                .then(Commands.argument("day", IntegerArgumentType.integer(1, 31))
                                                        .executes(ctx -> {
                                                            int limit = IntegerArgumentType.getInteger(ctx, "limit");
                                                            int year = IntegerArgumentType.getInteger(ctx, "year");
                                                            int month = IntegerArgumentType.getInteger(ctx, "month");
                                                            int day = IntegerArgumentType.getInteger(ctx, "day");
                                                            try {
                                                                showOnlineTimeTop(ctx, limit, LocalDate.of(year, month, day));
                                                            } catch (DateTimeException e) {
                                                                ctx.getSource().getSender().sendMessage("§c日期无效");
                                                            }
                                                            return Command.SINGLE_SUCCESS;
                                                        })))))
                        .then(Commands.literal("weekly")
                                .executes(ctx -> {
                                    int limit = IntegerArgumentType.getInteger(ctx, "limit");
                                    showOnlineTimeTop(ctx, limit, PlayerDataManager.TimeRange.WEEKLY);
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.literal("monthly")
                                .executes(ctx -> {
                                    int limit = IntegerArgumentType.getInteger(ctx, "limit");
                                    showOnlineTimeTop(ctx, limit, PlayerDataManager.TimeRange.MONTHLY);
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.literal("yearly")
                                .executes(ctx -> {
                                    int limit = IntegerArgumentType.getInteger(ctx, "limit");
                                    showOnlineTimeTop(ctx, limit, PlayerDataManager.TimeRange.YEARLY);
                                    return Command.SINGLE_SUCCESS;
                                }))
                )
                .build();

        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands -> {
            // register your commands here ...
            commands.registrar().register(command, "查看在线时间排行榜", MainConfigFile.Commands.Show_Online_Time_Top.get());
        });
    }

    private void showOnlineTimeTop(CommandContext<CommandSourceStack> ctx, int limit, PlayerDataManager.TimeRange range) {
        CommandSender sender = ctx.getSource().getSender();

        // 异步查询
        playerDataManager.getTopPlayTimes(limit, range)
                .thenAccept(uuidTimeMap -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (uuidTimeMap.isEmpty()) {
                        sender.sendMessage("§c暂无数据");
                        return;
                    }
                    sender.sendMessage("§e===== 在线时间排行榜 §6(" + range.getName() + ") §e=====");
                    sendOnlineTimeTopMessage(sender, uuidTimeMap);
                }))
                .exceptionally(e -> {
                    plugin.getSLF4JLogger().error("获取排行榜失败", e);
                    Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage("§c获取排行榜数据失败"));
                    return null;
                });
    }

    private void showOnlineTimeTop(CommandContext<CommandSourceStack> ctx, int limit, LocalDate date) {
        CommandSender sender = ctx.getSource().getSender();

        // 异步查询
        playerDataManager.getTopPlayTimes(limit, date)
                .thenAccept(uuidTimeMap -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (uuidTimeMap.isEmpty()) {
                        sender.sendMessage("§c暂无数据");
                        return;
                    }
                    sender.sendMessage("§e===== 在线时间排行榜 §6(" + date + ") §e=====");
                    sendOnlineTimeTopMessage(sender, uuidTimeMap);
                }))
                .exceptionally(e -> {
                    plugin.getSLF4JLogger().error("获取排行榜失败", e);
                    Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage("§c获取排行榜数据失败"));
                    return null;
                });
    }

    private void sendOnlineTimeTopMessage(CommandSender sender, Map<UUID, Long> uuidTimeMap) {
        int rank = 1;
        for (Map.Entry<UUID, Long> entry : uuidTimeMap.entrySet()) {
            UUID uuid = entry.getKey();
            long playTime = entry.getValue();

            // 获取玩家名称
            OfflinePlayer player = Bukkit.getOfflinePlayer(uuid);
            String playerName = player.getName();

            String timeFormatted = playerDataManager.formatDuration(playTime);
            sender.sendMessage(String.format("§6#%d §a%s §7- §b%s", rank++, playerName, timeFormatted));
        }
    }
}
