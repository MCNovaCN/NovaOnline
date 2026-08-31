package top.mcnova.novaOnline.manager;

import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.DataTables;
import top.mcnova.novaOnline.storage.DatabaseManager;
import top.mcnova.novaOnline.util.Logger;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class PlayerDataManager {

    private final DatabaseManager database;

    private final String insertSessionSql;
    private final String closeLatestSessionSql;
    private final String totalPlayTimeSql;
    private final String playTimeInRangeSql;
    private final String topPlayTimeSql;
    private final String insertRewardClaimSql;
    private final String latestClaimByUuidSql;
    private final String latestClaimByUuidOrIpSql;
    private final String allLatestClaimsSql;

    private final Map<UUID, PlaytimeSnapshot> playTimeCache = new ConcurrentHashMap<>();
    private final Map<UUID, String> ipCache = new ConcurrentHashMap<>();

    public PlayerDataManager(Main plugin) {
        this.database = plugin.getDatabaseManager();

        String sessions = DataTables.PlayerData.getTableName();
        String rewards = DataTables.PlayerReward.getTableName();

        insertSessionSql = "INSERT INTO " + sessions + " (uuid) VALUES (?)";
        closeLatestSessionSql = "UPDATE " + sessions + " SET quit_time = ? "
                + "WHERE uuid = ? AND quit_time IS NULL ORDER BY join_time DESC LIMIT 1";
        totalPlayTimeSql = "SELECT SUM(TIMESTAMPDIFF(SECOND, join_time, IFNULL(quit_time, NOW()))) AS seconds "
                + "FROM " + sessions + " WHERE uuid = ?";
        playTimeInRangeSql = "SELECT SUM(TIMESTAMPDIFF(SECOND, GREATEST(join_time, ?), LEAST(IFNULL(quit_time, NOW()), ?))) AS seconds "
                + "FROM " + sessions + " WHERE uuid = ? AND join_time < ? AND (quit_time > ? OR quit_time IS NULL)";
        topPlayTimeSql = "SELECT uuid, SUM(TIMESTAMPDIFF(SECOND, GREATEST(join_time, ?), LEAST(IFNULL(quit_time, NOW()), ?))) AS seconds "
                + "FROM " + sessions + " WHERE join_time < ? AND (quit_time > ? OR quit_time IS NULL) "
                + "GROUP BY uuid ORDER BY seconds DESC LIMIT ?";
        insertRewardClaimSql = "INSERT INTO " + rewards + " (uuid, reward_id, ip) VALUES (?, ?, ?)";
        latestClaimByUuidSql = "SELECT MAX(time) AS time FROM " + rewards + " WHERE reward_id = ? AND uuid = ?";
        latestClaimByUuidOrIpSql = "SELECT MAX(time) AS time FROM " + rewards + " WHERE reward_id = ? AND (uuid = ? OR ip = ?)";
        allLatestClaimsSql = "SELECT reward_id, MAX(time) AS time FROM " + rewards
                + " WHERE uuid = ? OR ip = ? GROUP BY reward_id";
    }

    public boolean isTotalPlayTimeCached(UUID uuid) {
        return playTimeCache.containsKey(uuid);
    }

    /**
     * 返回缓存的总在线时长，并叠加自缓存以来玩家继续在线的时间。
     */
    public long getCachedTotalPlayTime(UUID uuid) {
        PlaytimeSnapshot snapshot = playTimeCache.get(uuid);
        return snapshot == null ? 0L : snapshot.currentSeconds();
    }

    public CompletableFuture<Long> refreshTotalPlayTimeCache(Player player) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        return getTotalPlayTime(uuid)
                .thenApply(seconds -> {
                    playTimeCache.put(uuid, new PlaytimeSnapshot(seconds, System.currentTimeMillis()));
                    Logger.debug("已缓存玩家 {} 的总在线时长：{} 秒", name, seconds);
                    return seconds;
                })
                .exceptionally(e -> {
                    Logger.error("获取玩家 {} 的在线时长失败", name, e);
                    return 0L;
                });
    }

    public void clearPlayerCache(UUID uuid) {
        playTimeCache.remove(uuid);
        ipCache.remove(uuid);
    }

    public String updatePlayerIp(Player player) {
        String ip = readPlayerIp(player);
        if (ip != null && !ip.isEmpty()) {
            ipCache.put(player.getUniqueId(), ip);
            Logger.debug("已缓存玩家 {} 的 IP 地址：{}", player.getName(), ip);
        }
        return ip;
    }

    public String getOrCachePlayerIp(Player player) {
        String cached = ipCache.get(player.getUniqueId());
        return cached == null || cached.isEmpty() ? updatePlayerIp(player) : cached;
    }

    public boolean isLocalIp(String ip) {
        if (ip == null || ip.isEmpty()) {
            return false;
        }
        if (ip.equalsIgnoreCase("localhost")) {
            return true;
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            return address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isSiteLocalAddress();
        } catch (UnknownHostException e) {
            Logger.warn("无法解析玩家IP地址：{}", ip);
            return false;
        }
    }

    private static String readPlayerIp(Player player) {
        InetSocketAddress address = player.getAddress();
        if (address == null) {
            return null;
        }
        InetAddress resolved = address.getAddress();
        return resolved != null ? resolved.getHostAddress() : address.getHostString();
    }

    public CompletableFuture<Void> recordLogin(Player player) {
        return database.update(insertSessionSql, player.getUniqueId().toString()).thenAccept(ignored -> {
        });
    }

    public CompletableFuture<Void> recordLogout(Player player) {
        clearPlayerCache(player.getUniqueId());
        return recordLogout(player.getUniqueId());
    }

    public CompletableFuture<Void> recordLogout(UUID uuid) {
        return database.update(closeLatestSessionSql, new Timestamp(System.currentTimeMillis()), uuid.toString())
                .thenAccept(ignored -> {
                });
    }

    public CompletableFuture<Long> getTotalPlayTime(UUID uuid) {
        return database.query(totalPlayTimeSql, PlayerDataManager::readSeconds, uuid.toString());
    }

    public CompletableFuture<Long> getDailyPlayTime(UUID uuid) {
        return playTimeSince(uuid, TimeRange.DAILY);
    }

    public CompletableFuture<Long> getWeeklyPlayTime(UUID uuid) {
        return playTimeSince(uuid, TimeRange.WEEKLY);
    }

    public CompletableFuture<Long> getMonthlyPlayTime(UUID uuid) {
        return playTimeSince(uuid, TimeRange.MONTHLY);
    }

    public CompletableFuture<Long> getYearlyPlayTime(UUID uuid) {
        return playTimeSince(uuid, TimeRange.YEARLY);
    }

    public CompletableFuture<Long> getPlayTime(UUID uuid, RewardItem.Type type) {
        return switch (type) {
            case Once, Daily -> getDailyPlayTime(uuid);
            case Weekly -> getWeeklyPlayTime(uuid);
            case Monthly -> getMonthlyPlayTime(uuid);
            case Yearly -> getYearlyPlayTime(uuid);
        };
    }

    public CompletableFuture<Map<UUID, Long>> getTopPlayTimes(int limit, TimeRange range) {
        LocalDateTime now = LocalDateTime.now();
        return topPlayTimes(limit, range.startOf(now), now);
    }

    public CompletableFuture<Map<UUID, Long>> getTopPlayTimes(int limit, LocalDate date) {
        return topPlayTimes(limit, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
    }

    public CompletableFuture<Void> recordRewardClaim(UUID uuid, String rewardId, String ip) {
        return database.update(insertRewardClaimSql, uuid.toString(), rewardId, ip).thenAccept(ignored -> {
        });
    }

    /**
     * 同一奖励下，该 UUID 或该 IP 最近一次的领取时间，未领取过则为 {@code null}。
     */
    public CompletableFuture<Timestamp> getLatestReceiveRewardTime(UUID uuid, String ip, String rewardId) {
        if (ip == null || ip.isEmpty()) {
            return database.query(latestClaimByUuidSql, PlayerDataManager::readTime, rewardId, uuid.toString());
        }
        return database.query(latestClaimByUuidOrIpSql, PlayerDataManager::readTime, rewardId, uuid.toString(), ip);
    }

    /**
     * 一次取回该玩家所有奖励的最近领取时间，用于需要同时判断多个奖励的场景。
     * IP 为空时传 null，SQL 里 {@code ip = NULL} 恒不成立，等价于只按 UUID 匹配。
     */
    public CompletableFuture<Map<String, Timestamp>> getLatestReceiveRewardTimes(UUID uuid, String ip) {
        return database.query(allLatestClaimsSql, PlayerDataManager::readClaims,
                uuid.toString(), ip == null || ip.isEmpty() ? null : ip);
    }

    private CompletableFuture<Long> playTimeSince(UUID uuid, TimeRange range) {
        LocalDateTime now = LocalDateTime.now();
        Timestamp from = Timestamp.valueOf(range.startOf(now));
        Timestamp to = Timestamp.valueOf(now);
        return database.query(playTimeInRangeSql, PlayerDataManager::readSeconds, from, to, uuid.toString(), to, from);
    }

    private CompletableFuture<Map<UUID, Long>> topPlayTimes(int limit, LocalDateTime start, LocalDateTime end) {
        Timestamp from = Timestamp.valueOf(start);
        Timestamp to = Timestamp.valueOf(end);
        return database.query(topPlayTimeSql, PlayerDataManager::readRanking, from, to, to, from, limit);
    }

    private static long readSeconds(ResultSet resultSet) throws SQLException {
        return resultSet.next() ? resultSet.getLong("seconds") : 0L;
    }

    private static Timestamp readTime(ResultSet resultSet) throws SQLException {
        return resultSet.next() ? resultSet.getTimestamp("time") : null;
    }

    private static Map<UUID, Long> readRanking(ResultSet resultSet) throws SQLException {
        Map<UUID, Long> ranking = new LinkedHashMap<>();
        while (resultSet.next()) {
            ranking.put(UUID.fromString(resultSet.getString("uuid")), resultSet.getLong("seconds"));
        }
        return ranking;
    }

    private static Map<String, Timestamp> readClaims(ResultSet resultSet) throws SQLException {
        Map<String, Timestamp> claims = new HashMap<>();
        while (resultSet.next()) {
            claims.put(resultSet.getString("reward_id"), resultSet.getTimestamp("time"));
        }
        return claims;
    }

    private record PlaytimeSnapshot(long seconds, long capturedAtMillis) {
        long currentSeconds() {
            long elapsed = TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis() - capturedAtMillis);
            return seconds + Math.max(0L, elapsed);
        }
    }

    public enum TimeRange {
        DAILY("日"), WEEKLY("周"), MONTHLY("月"), YEARLY("年"), TOTAL("总");

        private final String name;

        TimeRange(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public static TimeRange fromString(String name) {
            TimeRange range = parse(name);
            return range == null ? TOTAL : range;
        }

        public static TimeRange parse(String name) {
            if (name == null) {
                return null;
            }
            if (name.equalsIgnoreCase("day")) {
                return DAILY;
            }
            for (TimeRange range : values()) {
                if (range.name().equalsIgnoreCase(name)) {
                    return range;
                }
            }
            return null;
        }

        LocalDateTime startOf(LocalDateTime now) {
            LocalDate date = now.toLocalDate();
            return switch (this) {
                case DAILY -> date.atStartOfDay();
                case WEEKLY -> date.with(DayOfWeek.MONDAY).atStartOfDay();
                case MONTHLY -> date.withDayOfMonth(1).atStartOfDay();
                case YEARLY -> date.withDayOfYear(1).atStartOfDay();
                case TOTAL -> LocalDate.EPOCH.atStartOfDay();
            };
        }
    }
}
