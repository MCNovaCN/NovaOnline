package top.mcnova.novaOnline.manager;

import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.menu.model.RewardStatus;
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
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerDataManager {

    private final DatabaseManager database;

    private final PlayerSessions sessions;
    private final String totalPlayTimeSql;
    private final String statsSql;
    private final Map<TimeRange, Ranking> rankings = new EnumMap<>(TimeRange.class);
    private final Map<StatsKey, CompletableFuture<Stats>> loading = new ConcurrentHashMap<>();
    private final String playTimeInRangeSql;
    private final String topPlayTimeSql;
    private final String insertRewardClaimSql;
    private final String lockRewardSql;
    private final String latestClaimByUuidOrIpSql;
    private final String allLatestClaimsSql;

    private final Map<UUID, String> ipCache = new ConcurrentHashMap<>();

    public PlayerDataManager(Main plugin) {
        this(plugin.getDatabaseManager());
    }

    PlayerDataManager(DatabaseManager database) {
        this.database = database;

        String sessions = DataTables.PlayerData.getTableName();
        String rewards = DataTables.PlayerReward.getTableName();

        this.sessions = new PlayerSessions(database, sessions);
        // 心跳每 30 秒写一次。中断超过 90 秒时，只统计到最后已知在线时间。
        // 旧版没有任何退出或心跳信息的残留记录无法推断时长，保留原行以供核对。
        // 所有边界使用同一个应用时间，避免 MySQL 与服务器时区不同导致会话跳变。
        String end = "COALESCE(quit_time, CASE WHEN TIMESTAMPDIFF(SECOND, last_seen, ?) >= 91 "
                + "THEN last_seen WHEN last_seen IS NOT NULL THEN ? END, join_time)";
        String duration = "SUM(GREATEST(0, TIMESTAMPDIFF(SECOND, join_time, " + end + ")))";
        totalPlayTimeSql = "SELECT " + duration + " AS seconds FROM " + sessions + " WHERE uuid = ?";
        String overlap = "SUM(GREATEST(0, TIMESTAMPDIFF(SECOND, GREATEST(join_time, ?), LEAST("
                + end + ", ?)))) AS seconds FROM " + sessions;
        String inRange = "join_time < ? AND (quit_time > ? OR quit_time IS NULL)";
        playTimeInRangeSql = "SELECT " + overlap + " WHERE uuid = ? AND " + inRange;
        topPlayTimeSql = "SELECT uuid, " + overlap + " WHERE " + inRange
                + " GROUP BY uuid HAVING seconds > 0 ORDER BY seconds DESC, uuid LIMIT ?";
        String period = "SUM(GREATEST(0, TIMESTAMPDIFF(SECOND, GREATEST(join_time, ?), ended)))";
        statsSql = "SELECT " + period + ", " + period + ", " + period + ", " + period
                + ", SUM(GREATEST(0, TIMESTAMPDIFF(SECOND, join_time, ended)))"
                + " FROM (SELECT join_time, LEAST(" + end + ", ?) AS ended FROM " + sessions + " WHERE uuid = ?) AS times";
        insertRewardClaimSql = "INSERT INTO " + rewards
                + " (uuid, reward_id, ip, time, delivery_state) VALUES (?, ?, ?, ?, 'pending')";
        lockRewardSql = "INSERT INTO " + DataTables.RewardLock.getTableName()
                + " (reward_id) VALUES (?) ON DUPLICATE KEY UPDATE reward_id = reward_id";
        latestClaimByUuidOrIpSql = "SELECT MAX(time) AS time FROM " + rewards + " WHERE reward_id = ? AND (uuid = ? OR ip = ?)";
        allLatestClaimsSql = "SELECT reward_id, MAX(time) AS time FROM " + rewards
                + " WHERE uuid = ? OR ip = ? GROUP BY reward_id";
    }

    public boolean isTotalPlayTimeCached(UUID uuid) {
        return sessions.cached(uuid) != null;
    }

    /**
     * 返回缓存的总在线时长，并叠加自缓存以来玩家继续在线的时间。
     */
    public long getCachedTotalPlayTime(UUID uuid) {
        Long seconds = sessions.cached(uuid);
        return seconds == null ? 0L : seconds;
    }

    public CompletableFuture<Long> refreshTotalPlayTimeCache(Player player) {
        UUID uuid = player.getUniqueId();
        return sessions.refresh(uuid, () -> getTotalPlayTime(uuid));
    }

    public String updatePlayerIp(Player player) {
        String ip = readPlayerIp(player);
        if (ip != null && !ip.isEmpty()) {
            ipCache.put(player.getUniqueId(), ip);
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
        return resolved != null ? resolved.getHostAddress() : null;
    }

    public CompletableFuture<Long> recordLogin(Player player) {
        sessions.login(player.getUniqueId());
        updatePlayerIp(player);
        return refreshTotalPlayTimeCache(player);
    }

    public CompletableFuture<Void> recordLogout(Player player) {
        UUID uuid = player.getUniqueId();
        ipCache.remove(uuid);
        return sessions.logout(uuid);
    }

    public CompletableFuture<Void> closeAllSessions() {
        ipCache.clear();
        return sessions.closeAll();
    }

    public void heartbeat() {
        sessions.heartbeat().exceptionally(error -> {
            Logger.error("保存玩家最后在线时间失败", error);
            return 0;
        });
    }

    public CompletableFuture<Long> getTotalPlayTime(UUID uuid) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now().withNano(0));
        return database.query(totalPlayTimeSql, PlayerDataManager::readSeconds, now, now, uuid.toString());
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

    public record Stats(long daily, long weekly, long monthly, long yearly, long total) {
        long seconds(TimeRange range) {
            return switch (range) {
                case DAILY -> daily;
                case WEEKLY -> weekly;
                case MONTHLY -> monthly;
                case YEARLY -> yearly;
                case TOTAL -> total;
            };
        }
    }

    private record StatsKey(UUID uuid, LocalDate date) {}

    public CompletableFuture<Stats> getStats(UUID uuid) {
        return getStats(uuid, LocalDateTime.now().withNano(0));
    }

    private CompletableFuture<Stats> getStats(UUID uuid, LocalDateTime now) {
        StatsKey key = new StatsKey(uuid, now.toLocalDate());
        var request = loading.computeIfAbsent(key, ignored -> {
            Timestamp to = Timestamp.valueOf(now);
            return database.query(statsSql, rows -> {
                rows.next();
                return new Stats(rows.getLong(1), rows.getLong(2), rows.getLong(3), rows.getLong(4), rows.getLong(5));
            }, Timestamp.valueOf(TimeRange.DAILY.startOf(now)), Timestamp.valueOf(TimeRange.WEEKLY.startOf(now)),
                    Timestamp.valueOf(TimeRange.MONTHLY.startOf(now)), Timestamp.valueOf(TimeRange.YEARLY.startOf(now)),
                    to, to, to, uuid.toString());
        });
        // 回调在 computeIfAbsent 之外注册，立即完成或被拒绝的请求也可安全移除。
        return request.whenComplete((result, failure) -> loading.remove(key, request));
    }

    public CompletableFuture<Map<RewardItem, RewardStatus>> rewardStatuses(UUID uuid, String ip, List<RewardItem> rewards) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        return getStats(uuid, now).thenCombine(getLatestReceiveRewardTimes(uuid, ip), (stats, latest) -> {
            Map<RewardItem, RewardStatus> statuses = new LinkedHashMap<>();
            for (RewardItem reward : rewards) {
                long seconds = stats.seconds(reward.getType().range());
                statuses.put(reward, reward.resolveStatus(seconds, latest.get(reward.getRewardId()), now));
            }
            return statuses;
        });
    }

    private record Ranking(LocalDateTime start, long created, CompletableFuture<Map<UUID, Long>> result) {}

    public CompletableFuture<Map<UUID, Long>> getTopPlayTimes(int limit, TimeRange range) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LocalDateTime start = range.startOf(now);
        Ranking ranking;
        synchronized (rankings) {
            ranking = rankings.get(range);
            long nanos = System.nanoTime();
            if (ranking == null || !ranking.start.equals(start) || ranking.result.isCompletedExceptionally()
                    || (ranking.result.isDone() && nanos - ranking.created >= 2_000_000_000L)) {
                ranking = new Ranking(start, nanos, topPlayTimes(100, start, now));
                rankings.put(range, ranking);
            }
        }
        return ranking.result.thenApply(all -> {
            Map<UUID, Long> page = new LinkedHashMap<>();
            for (var entry : all.entrySet()) {
                if (page.size() >= limit) break;
                page.put(entry.getKey(), entry.getValue());
            }
            return Collections.unmodifiableMap(page);
        });
    }

    public CompletableFuture<Map<UUID, Long>> getTopPlayTimes(int limit, LocalDate date) {
        LocalDate today = LocalDate.now();
        if (date.equals(today)) return getTopPlayTimes(limit, TimeRange.DAILY);
        if (date.isAfter(today)) {
            return CompletableFuture.completedFuture(Map.of());
        }
        return topPlayTimes(limit, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
    }

    // 先锁 UUID 再锁 IP，所有实例顺序相同。固定桶数避免锁表随玩家增长，不在锁表存储 IP。
    // 哈希碰撞只会让请求排队，资格查询仍使用完整 UUID 和地址。
    public CompletableFuture<Claim> tryClaim(UUID uuid, String ip, RewardItem reward) {
        if (ip == null || ip.isBlank()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("缺少领奖 IP"));
        }
        String key = uuid.toString();
        String rewardId = reward.getRewardId();
        return database.transaction(connection -> {
            DatabaseManager.update(connection, lockRewardSql, "u:" + (uuid.hashCode() & 4095));
            DatabaseManager.update(connection, lockRewardSql, "i:" + (ip.hashCode() & 4095));
            LocalDateTime now = LocalDateTime.now().withNano(0);
            Timestamp latest = DatabaseManager.query(connection, latestClaimByUuidOrIpSql,
                    PlayerDataManager::readTime, rewardId, key, ip);
            TimeRange range = reward.getType().range();
            RewardStatus preliminary = reward.resolveStatus(0, latest, now);
            if (preliminary != RewardStatus.CANNOT_CLAIM && preliminary != RewardStatus.CAN_CLAIM) {
                return new Claim(preliminary, 0);
            }
            Timestamp from = Timestamp.valueOf(range.startOf(now));
            Timestamp to = Timestamp.valueOf(now);
            long seconds = preliminary == RewardStatus.CAN_CLAIM ? 0 : range == TimeRange.TOTAL
                    ? DatabaseManager.query(connection, totalPlayTimeSql, PlayerDataManager::readSeconds, to, to, key)
                    : DatabaseManager.query(connection, playTimeInRangeSql, PlayerDataManager::readSeconds,
                            from, to, to, to, key, to, from);
            RewardStatus status = reward.resolveStatus(seconds, latest, now);
            if (status != RewardStatus.CAN_CLAIM) {
                return new Claim(status, 0);
            }
            long id = DatabaseManager.insert(connection, insertRewardClaimSql, key, rewardId, ip, to);
            return new Claim(status, id);
        });
    }

    CompletableFuture<Void> cancelUndelivered(Claim claim) {
        if (claim.status() != RewardStatus.CAN_CLAIM) {
            return CompletableFuture.completedFuture(null);
        }
        return database.update("DELETE FROM " + DataTables.PlayerReward.getTableName()
                + " WHERE id = ? AND delivery_state = 'pending'", claim.id()).thenAccept(count -> checkTransition(claim, count));
    }

    CompletableFuture<Void> finishDelivery(Claim claim, boolean successful) {
        return database.update("UPDATE " + DataTables.PlayerReward.getTableName()
                + " SET delivery_state = ? WHERE id = ? AND delivery_state = 'pending'",
                successful ? "delivered" : "review", claim.id()).thenAccept(count -> checkTransition(claim, count));
    }

    private static void checkTransition(Claim claim, int count) {
        if (count != 1) throw new IllegalStateException("领取记录已处理或不存在：" + claim.id());
    }

    public record Claim(RewardStatus status, long id) {}

    /**
     * 一次取回该玩家所有奖励的最近领取时间，用于需要同时判断多个奖励的场景。
     * IP 为空时传 null，SQL 里 {@code ip = NULL} 恒不成立，等价于只按 UUID 匹配。
     */
    public CompletableFuture<Map<String, Timestamp>> getLatestReceiveRewardTimes(UUID uuid, String ip) {
        return database.query(allLatestClaimsSql, PlayerDataManager::readClaims,
                uuid.toString(), ip == null || ip.isEmpty() ? null : ip);
    }

    private CompletableFuture<Long> playTimeSince(UUID uuid, TimeRange range) {
        return playTimeSince(uuid, range, LocalDateTime.now().withNano(0));
    }

    private CompletableFuture<Long> playTimeSince(UUID uuid, TimeRange range, LocalDateTime now) {
        Timestamp from = Timestamp.valueOf(range.startOf(now));
        Timestamp to = Timestamp.valueOf(now);
        return database.query(playTimeInRangeSql, PlayerDataManager::readSeconds, from, to, to, to, uuid.toString(), to, from);
    }

    private CompletableFuture<Map<UUID, Long>> topPlayTimes(int limit, LocalDateTime start, LocalDateTime end) {
        Timestamp from = Timestamp.valueOf(start);
        Timestamp to = Timestamp.valueOf(end);
        Timestamp now = Timestamp.valueOf(LocalDateTime.now().withNano(0));
        return database.query(topPlayTimeSql, PlayerDataManager::readRanking, from, now, now, to, to, from, limit);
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

        public LocalDateTime startOf(LocalDateTime now) {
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
