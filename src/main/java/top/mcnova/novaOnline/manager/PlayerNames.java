package top.mcnova.novaOnline.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 只在主线程调用，避免重复查询离线资料。空结果同样短暂缓存，并限制总条数。 */
public final class PlayerNames {
    private record Entry(String name, long created) {}
    private final LinkedHashMap<UUID, Entry> names = new LinkedHashMap<>(128, 0.75f, true);

    public String lookup(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) return online.getName();
        long now = System.nanoTime();
        Entry cached = names.get(uuid);
        if (cached != null && now - cached.created < TimeUnit.MINUTES.toNanos(1)) return cached.name;
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        names.put(uuid, new Entry(name, now));
        if (names.size() > 2048) names.pollFirstEntry();
        return name;
    }

    public void remember(Player player) {
        names.put(player.getUniqueId(), new Entry(player.getName(), System.nanoTime()));
        if (names.size() > 2048) names.pollFirstEntry();
    }
}
