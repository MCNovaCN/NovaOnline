package top.mcnova.novaOnline.listener;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

public class PlayerCommand implements Listener {
    private final Main plugin;
    private PlayerDataManager playerDataManager;

    public PlayerCommand(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();
    }

    @EventHandler
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!MainConfigFile.Enable_Tpa_Limit.getOrDefault()) {
            return;
        }
        Player player = event.getPlayer();
        String command = event.getMessage();
        String[] args = command.split(" ");
        if (args.length == 1) {
            return;
        }
        String commandLabel = args[0];
        String targetPlayerName = args[1];
        Player target = Bukkit.getPlayer(targetPlayerName);
        if (target == null) {
            return;
        }
        if (!(commandLabel.equalsIgnoreCase("/tpa") ||
                commandLabel.equalsIgnoreCase("/huskhomes:tpa") ||
                commandLabel.equalsIgnoreCase("/tpahere") ||
                commandLabel.equalsIgnoreCase("/huskhomes:tpahere"))) {
            return;
        }
        if (playerDataManager.isTotalPlayTimeCached(player) && playerDataManager.isTotalPlayTimeCached(target)) {
            long playerTotalTime = playerDataManager.getCachedTotalPlayTime(player);
            long targetTotalTime = playerDataManager.getCachedTotalPlayTime(target);

            if (commandLabel.equalsIgnoreCase("/tpa") || commandLabel.equalsIgnoreCase("/huskhomes:tpa")) {
                if (playerTotalTime < MainConfigFile.Use_Tpa_After.getOrDefault() && targetTotalTime > MainConfigFile.Use_Tpa_After.getOrDefault()) {
                    Messages.NewPlayerCantTpaOldPlayer.send(player,
                            Placeholder.unparsed("target", target.getName()),
                            Placeholder.unparsed("total_time", playerDataManager.formatDuration(playerTotalTime)),
                            Placeholder.unparsed("need_time", playerDataManager.formatDuration(MainConfigFile.Use_Tpa_After.getOrDefault() - playerTotalTime)));
                    event.setCancelled(true);
                } else if (playerTotalTime > MainConfigFile.Use_Tpa_After.getOrDefault() && targetTotalTime < MainConfigFile.Use_Tpa_After.getOrDefault()) {
                    Messages.OldPlayerCantTpaNewPlayer.send(player,
                            Placeholder.unparsed("target", target.getName()),
                            Placeholder.unparsed("total_time", playerDataManager.formatDuration(targetTotalTime)),
                            Placeholder.unparsed("need_time", playerDataManager.formatDuration(MainConfigFile.Use_Tpa_After.getOrDefault() - targetTotalTime)));
                    event.setCancelled(true);
                }
            } else if (commandLabel.equalsIgnoreCase("/tpahere") || commandLabel.equalsIgnoreCase("/huskhomes:tpahere")) {
                if (playerTotalTime > MainConfigFile.Use_Tpa_After.getOrDefault() && targetTotalTime < MainConfigFile.Use_Tpa_After.getOrDefault()) {
                    Messages.OldPlayerCantTpaHereNewPlayer.send(player,
                            Placeholder.unparsed("target", target.getName()),
                            Placeholder.unparsed("total_time", playerDataManager.formatDuration(targetTotalTime)),
                            Placeholder.unparsed("need_time", playerDataManager.formatDuration(MainConfigFile.Use_Tpa_After.getOrDefault() - targetTotalTime)));
                    event.setCancelled(true);
                } else if (playerTotalTime < MainConfigFile.Use_Tpa_After.getOrDefault() && targetTotalTime > MainConfigFile.Use_Tpa_After.getOrDefault()) {
                    Messages.NewPlayerCantTpaHereOldPlayer.send(player,
                            Placeholder.unparsed("target", target.getName()),
                            Placeholder.unparsed("total_time", playerDataManager.formatDuration(playerTotalTime)),
                            Placeholder.unparsed("need_time", playerDataManager.formatDuration(MainConfigFile.Use_Tpa_After.getOrDefault() - playerTotalTime)));
                    event.setCancelled(true);
                }
            }
        } else {
            Messages.TotalTimeNotCached.send(player);
            playerDataManager.refreshTotalPlayTimeCache(player);
            event.setCancelled(true);
        }

    }
}
