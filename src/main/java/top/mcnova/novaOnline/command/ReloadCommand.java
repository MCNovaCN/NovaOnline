package top.mcnova.novaOnline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

public class ReloadCommand {

    public ReloadCommand(Main plugin) {
        LiteralCommandNode<CommandSourceStack> command = Commands.literal(MainConfigFile.Commands.Reload_Config.getFirst())
                .requires(source -> source.getSender().hasPermission("novaonline.admin"))
                .executes(ctx -> {
                    try {
                        plugin.getConfigManager().reload();
                    } catch (IllegalStateException e) {
                        plugin.getLogger().log(java.util.logging.Level.SEVERE, "配置重载失败", e);
                        ctx.getSource().getSender().sendMessage("配置重载失败，请检查控制台日志");
                        return 0;
                    }
                    plugin.getPlaytimePermissionService().reload();
                    plugin.getRewardReminderService().reload();
                    plugin.getCountdown().reload();
                    if (!plugin.getPlaytimeApi().restart()) {
                        ctx.getSource().getSender().sendMessage("配置已重载，但 HTTP 服务启动失败，请检查控制台日志");
                        return 0;
                    }

                    Messages.ReloadPluginSuccessful.send(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                })
                .build();

        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands ->
                commands.registrar().register(command, "重新加载配置文件",
                        MainConfigFile.Commands.Reload_Config.get()));
    }
}
