package top.mcnova.novaOnline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.manager.PlayerNames;
import top.mcnova.novaOnline.manager.PlayerDataManager.TimeRange;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Durations;
import top.mcnova.novaOnline.util.Logger;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import static top.mcnova.novaOnline.util.Components.mm;

public class OnlineTimeTopCommand {

    private static final int DEFAULT_LIMIT = 10;

    private final PlayerDataManager playerDataManager;
    private final Executor mainThread;
    private final PlayerNames names;

    public OnlineTimeTopCommand(Main plugin) {
        this.playerDataManager = plugin.getPlayerDataManager();
        this.mainThread = Bukkit.getScheduler().getMainThreadExecutor(plugin);
        this.names = plugin.getPlayerNames();

        LiteralCommandNode<CommandSourceStack> command = Commands.literal(MainConfigFile.Commands.Show_Online_Time_Top.getFirst())
                .executes(ctx -> show(ctx, DEFAULT_LIMIT, TimeRange.TOTAL))
                .then(Commands.argument("limit", IntegerArgumentType.integer(1, 100))
                        .executes(ctx -> show(ctx, limitOf(ctx), TimeRange.TOTAL))
                        .then(dailyNode())
                        .then(rangeNode("weekly", TimeRange.WEEKLY))
                        .then(rangeNode("monthly", TimeRange.MONTHLY))
                        .then(rangeNode("yearly", TimeRange.YEARLY)))
                .build();

        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands ->
                commands.registrar().register(command, "查看在线时间排行榜",
                        MainConfigFile.Commands.Show_Online_Time_Top.get()));
    }

    private LiteralArgumentBuilder<CommandSourceStack> rangeNode(String literal, TimeRange range) {
        return Commands.literal(literal).executes(ctx -> show(ctx, limitOf(ctx), range));
    }

    /**
     * daily 额外支持 {@code <年> <月> <日>}，用于查看某一天的排行。
     */
    private LiteralArgumentBuilder<CommandSourceStack> dailyNode() {
        return rangeNode("daily", TimeRange.DAILY)
                .then(Commands.argument("year", IntegerArgumentType.integer(1970))
                        .then(Commands.argument("month", IntegerArgumentType.integer(1, 12))
                                .then(Commands.argument("day", IntegerArgumentType.integer(1, 31))
                                        .executes(ctx -> {
                                            try {
                                                LocalDate date = LocalDate.of(
                                                        IntegerArgumentType.getInteger(ctx, "year"),
                                                        IntegerArgumentType.getInteger(ctx, "month"),
                                                        IntegerArgumentType.getInteger(ctx, "day"));
                                                return show(ctx, limitOf(ctx), date);
                                            } catch (DateTimeException e) {
                                                ctx.getSource().getSender().sendMessage(mm("<red>日期无效"));
                                                return Command.SINGLE_SUCCESS;
                                            }
                                        }))));
    }

    private static int limitOf(CommandContext<CommandSourceStack> ctx) {
        return IntegerArgumentType.getInteger(ctx, "limit");
    }

    private int show(CommandContext<CommandSourceStack> ctx, int limit, TimeRange range) {
        return send(ctx.getSource().getSender(),
                playerDataManager.getTopPlayTimes(limit, range),
                range.getName());
    }

    private int show(CommandContext<CommandSourceStack> ctx, int limit, LocalDate date) {
        return send(ctx.getSource().getSender(),
                playerDataManager.getTopPlayTimes(limit, date),
                date.toString());
    }

    private int send(CommandSender sender, CompletableFuture<Map<UUID, Long>> ranking, String title) {
        ranking.thenAcceptAsync(entries -> {
            if (entries.isEmpty()) {
                sender.sendMessage(mm("<red>暂无数据"));
                return;
            }
            sender.sendMessage(mm("<yellow>===== 在线时间排行榜 <gold>(" + title + ") <yellow>====="));
            int rank = 1;
            for (Map.Entry<UUID, Long> entry : entries.entrySet()) {
                String name = names.lookup(entry.getKey());
                sender.sendMessage(mm("<gold>#%d <green>%s <gray>- <aqua>%s"
                        .formatted(rank++, name == null ? entry.getKey().toString() : name,
                                Durations.format(entry.getValue()))));
            }
        }, mainThread).exceptionallyAsync(e -> {
            Logger.error("获取在线时间排行榜失败", e);
            sender.sendMessage(mm("<red>获取排行榜数据失败"));
            return null;
        }, mainThread);
        return Command.SINGLE_SUCCESS;
    }
}
