package top.mcnova.novaOnline.command;

import top.mcnova.novaOnline.Main;

/**
 * 注册插件的所有命令。
 */
public class CommandManager {

    public CommandManager(Main plugin) {
        new OnlineTimeCommand(plugin);
        new OnlineTimeTopCommand(plugin);
        new RewardMenuCommand(plugin);
        new ReloadCommand(plugin);
    }
}
