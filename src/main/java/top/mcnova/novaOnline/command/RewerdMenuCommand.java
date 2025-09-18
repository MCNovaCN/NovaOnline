package top.mcnova.novaOnline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.RewardMenu;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.util.UUID;

public class RewerdMenuCommand {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;

    public RewerdMenuCommand(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();

        LiteralCommandNode<CommandSourceStack> command = Commands.literal(MainConfigFile.Commands.Open_Online_Reward_Menu.getFirst())
                .requires(sender -> sender.getSender() instanceof Player)
                .executes(ctx -> {
                    Player player = (Player) ctx.getSource().getSender();
                    UUID uuid = player.getUniqueId();
                    new RewardMenu(plugin).open(player);

                    return Command.SINGLE_SUCCESS;
                }).build();

        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands -> {
            // register your commands here ...
            commands.registrar().register(command, "打开在线奖励菜单", MainConfigFile.Commands.Open_Online_Reward_Menu.get());
        });
    }

}
