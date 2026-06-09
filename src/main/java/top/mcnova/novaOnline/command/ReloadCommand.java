package top.mcnova.novaOnline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.ConfigManager;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

public class ReloadCommand {
    private Main plugin;
    private ConfigManager configManager;


    public ReloadCommand(Main plugin) {
        this.plugin = plugin;
        configManager = plugin.getConfigManager();

        LiteralCommandNode<CommandSourceStack> command = Commands.literal(MainConfigFile.Commands.Reload_Config.getFirst())
                .requires(ctx -> ctx.getSender().hasPermission("novaonline.admin"))
                .executes(ctx -> {
                    configManager.reloadConfigurations();
                    plugin.getPlaytimePermissionService().reload();
                    plugin.getPlaytimeApi().restart();

                    Messages.ReloadPluginSuccessful.send(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                }).build();

        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands -> {
            // register your commands here ...
            commands.registrar().register(command, "重新加载配置文件", MainConfigFile.Commands.Reload_Config.get());
        });
    }
}
