package top.mcnova.novaOnline.listener;

import fr.xephi.authme.events.LoginEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.util.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PlayerJoinOrQuit implements Listener {
    private final Main plugin;
    private final PlayerDataManager playerDataManager;

    public PlayerJoinOrQuit(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
//        playerDataManager.isPlayerOnline(player).thenAccept(isOnline -> {
//            if (!isOnline) {
//                playerDataManager.recordLogin(player);
//            }
//
//            // 缓存玩家总在线时长
//            playerDataManager.refreshTotalPlayTimeCache(player);
//        });
//      Logger.debug("address: {} address.toString: {} getHostName: {} getHostString: {}",player.getAddress().toString(),player.getAddress().getAddress().toString(),player.getAddress().getHostName(),player.getAddress().getHostString());
    }

    @EventHandler
    public void onLogin(LoginEvent event) {
        Player player = event.getPlayer();
        playerDataManager.isPlayerOnline(player).thenAccept(isOnline -> {
            if (!isOnline) {
                playerDataManager.recordLogin(player);
            }
            // 缓存玩家总在线时长
            playerDataManager.refreshTotalPlayTimeCache(player);
        });
    }


    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        playerDataManager.recordLogout(player);
    }

    @EventHandler
    public void onKick(PlayerKickEvent event) {
        Player player = event.getPlayer();
        playerDataManager.recordLogout(player);
    }

//    @EventHandler
//    public void onDisable(PluginDisableEvent event) {
//    TODO：有任何插件被关闭都会触发这个事件，不是本插件被关闭才会触发，如果要监听本插件被关闭，应该用主类的onDisable()方法！切记！不要酿成大祸了！

//        // 记录所有在线玩家的退出时间
//        for(Player player : Bukkit.getOnlinePlayers()) {
//            plugin.getPlayerDataManager().recordLogout(player);
//        }
//    }

}
