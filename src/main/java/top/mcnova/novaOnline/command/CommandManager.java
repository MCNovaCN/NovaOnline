package top.mcnova.novaOnline.command;

import top.mcnova.novaOnline.Main;

public class CommandManager {
    private final Main plugin;

    public CommandManager(Main plugin) {
        this.plugin = plugin;

        new OnlineTimeCommand(plugin);
        new RewerdMenuCommand(plugin);
        new OnlineTimeTopCommand(plugin);
        new ReloadCommand(plugin);
    }
}
