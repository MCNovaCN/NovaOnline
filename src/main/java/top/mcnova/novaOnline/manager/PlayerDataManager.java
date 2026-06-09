package top.mcnova.novaOnline.manager;

import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.DataTables;
import top.mcnova.novaOnline.storage.DatabaseManager;
import top.mcnova.novaOnline.util.Logger;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class PlayerDataManager {
    private final Main plugin;
    private final DatabaseManager databaseManager;

    private final Map<UUID, Long> totalPlayTimeCache = new ConcurrentHashMap<>();

    private final Map<UUID, Long> totalPlayTimeCacheUpdatedAt = new ConcurrentHashMap<>();

    private final Map<UUID, String> playerIpCache = new ConcurrentHashMap<>();

    public PlayerDataManager(Main plugin) {
        this.plugin = plugin;
        databaseManager = plugin.getDatabaseManager();
    }

    public boolean isTotalPlayTimeCached(Player player) {
        return isTotalPlayTimeCached(player.getUniqueId());
    }

    public boolean isTotalPlayTimeCached(UUID uuid) {
        return totalPlayTimeCache.containsKey(uuid);
    }

    public long getCachedTotalPlayTime(Player player) {
        return getCachedTotalPlayTime(player.getUniqueId());
    }

    public long getCachedTotalPlayTime(UUID uuid) {
        Long baseSeconds = totalPlayTimeCache.get(uuid);
        if (baseSeconds == null) {
            return 0L;
        }
        Long updatedAt = totalPlayTimeCacheUpdatedAt.get(uuid);
        if (updatedAt == null) {
            return baseSeconds;
        }
        long elapsedSeconds = Math.max(0L, TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis() - updatedAt));
        return baseSeconds + elapsedSeconds;
    }

    // 获取带缓存的在线时长
    public CompletableFuture<Long> getCachedTotalPlayTimeOrRefresh(Player player) {
        Long cached = totalPlayTimeCache.get(player.getUniqueId());
        if (cached != null) {
            return CompletableFuture.completedFuture(getCachedTotalPlayTime(player));
        }
        return refreshTotalPlayTimeCache(player);
    }

    // 刷新缓存
    public CompletableFuture<Long> refreshTotalPlayTimeCache(Player player) {
        UUID uuid = player.getUniqueId();
        String playerName = player.getName();
        return getTotalPlayTime(uuid)
                .thenApply(seconds -> {
                    totalPlayTimeCache.put(uuid, seconds);
                    totalPlayTimeCacheUpdatedAt.put(uuid, System.currentTimeMillis());
                    Logger.debug("已缓存玩家 {} 的总在线时长: {} 秒", playerName, seconds);
                    return seconds;
                }).exceptionally(e -> {
                    Logger.error("获取玩家在线时长失败: " + e.getMessage(), e);
                    return 0L;
                });
    }

    // 清除缓存（玩家退出时调用）
    public void clearPlayTimeCache(UUID uuid) {
        totalPlayTimeCache.remove(uuid);
        totalPlayTimeCacheUpdatedAt.remove(uuid);
    }

    public void clearPlayerIpCache(UUID uuid) {
        playerIpCache.remove(uuid);
    }

    public void clearPlayerCache(UUID uuid) {
        clearPlayTimeCache(uuid);
        clearPlayerIpCache(uuid);
    }

    public String updatePlayerIp(Player player) {
        Logger.debug("正在更新玩家 {} 的 IP 地址", player.getName());
        String ip = getPlayerIP(player);
        if (ip != null && !ip.isEmpty()) {
            playerIpCache.put(player.getUniqueId(), ip);
            Logger.debug("已缓存玩家 {} 的 IP 地址: {}", player.getName(), ip);
        }
        return ip;
    }

    private String getPlayerIP(Player player) {
        try {
            InetSocketAddress address = player.getAddress();
            if (address == null) {
                return null;
            }
            if (address.getAddress() != null) {
                return address.getAddress().getHostAddress();
            }
            return address.getHostString();
        } catch (Exception e) {
            Logger.error("获取玩家IP地址失败: {}", e.getMessage());
            return null;
        }
    }

    public boolean isPlayerIpCached(Player player) {
        return playerIpCache.containsKey(player.getUniqueId());
    }

    public String getCachedPlayerIp(Player player) {
        return playerIpCache.get(player.getUniqueId());
    }

    public String getOrCachePlayerIp(Player player) {
        String cached = getCachedPlayerIp(player);
        if (cached != null && !cached.isEmpty()) {
            return cached;
        }
        return updatePlayerIp(player);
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
        } catch (Exception e) {
            Logger.warn("无法解析玩家IP地址: {}", ip);
            return false;
        }
    }

    // 记录玩家登录
    public CompletableFuture<Void> recordLogin(Player player) {
        String sql = "INSERT INTO " + DataTables.PlayerData.getTableName() + " (uuid) VALUES (?)";
        return executeSQLAsync(sql, player.getUniqueId().toString());
    }

    // 记录玩家登出
    public CompletableFuture<Void> recordLogout(Player player) {
        clearPlayerCache(player.getUniqueId());
        return recordLogout(player.getUniqueId());
    }

    public CompletableFuture<Void> recordLogout(UUID uuid) {
        String sql = "UPDATE " + DataTables.PlayerData.getTableName() + " " +
                "SET quit_time = ? WHERE uuid = ? AND quit_time IS NULL ORDER BY join_time DESC LIMIT 1";
        return executeSQLAsync(sql, new Timestamp(System.currentTimeMillis()), uuid.toString());
    }

    private CompletableFuture<Void> executeSQLAsync(String sql, Object... params) {
        return CompletableFuture.runAsync(() -> databaseManager.executeSQL(sql, params))
                .exceptionally(e -> {
                    Logger.error("执行SQL失败: " + e.getMessage(), e);
                    return null;
                });
    }

    // 获取总在线时长
    public CompletableFuture<Long> getTotalPlayTime(UUID uuid) {
        String sql = "SELECT SUM(" +
                "TIMESTAMPDIFF(SECOND, " +
                "join_time, " +  // 直接使用 join_time
                "IFNULL(quit_time, NOW())" +  // 如果 quit_time 为 NULL，用当前时间
                ")) AS total_seconds " +
                "FROM " + DataTables.PlayerData.getTableName() + " " +
                "WHERE uuid = ?";  // 只按 UUID 筛选

        Logger.debug("SQL: {}", sql);
        Logger.debug("Params: uuid: {}", uuid.toString());

        return databaseManager.executeQuery(sql, uuid.toString())
                .thenApply(rs -> {
                    try {
                        return rs.next() ? rs.getLong("total_seconds") : 0L;
                    } catch (SQLException e) {
                        throw new RuntimeException("Failed to read ResultSet", e);
                    }
                });
    }

    // 获取玩家指定时间范围内的在线时长(秒)
    private CompletableFuture<Long> getPlayTimeInRange(UUID uuid, LocalDateTime start, LocalDateTime end) {
        String sql = "SELECT SUM(" +
                "TIMESTAMPDIFF(SECOND, " +
                "GREATEST(join_time, ?), " +
                "LEAST(IFNULL(quit_time, NOW()), ?)" +
                ")) AS total_seconds " +
                "FROM " + DataTables.PlayerData.getTableName() + " " +
                "WHERE uuid = ? " +
                "AND join_time <= ? " +
                "AND (quit_time >= ? OR quit_time IS NULL)";

        Logger.debug("SQL: {}", sql);
        Logger.debug("Params: uuid: {}, start: {}, end: {}", uuid.toString(), Timestamp.valueOf(start), Timestamp.valueOf(end));

        return databaseManager.executeQuery(sql,
                        Timestamp.valueOf(start), // GREATEST基准
                        Timestamp.valueOf(end),   // LEAST基准
                        uuid.toString(),
                        Timestamp.valueOf(end),   // join_time <= end
                        Timestamp.valueOf(start))  // quit_time >= start
                .thenApply(rs -> {
                    try {
                        return rs.next() ? rs.getLong("total_seconds") : 0L;
                    } catch (SQLException e) {
                        throw new RuntimeException("Failed to read ResultSet", e);
                    }
                });
    }


    // 获取当天在线时长
    public CompletableFuture<Long> getDailyPlayTime(UUID uuid) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = now.withHour(0).withMinute(0).withSecond(0);
        return getPlayTimeInRange(uuid, startOfDay, now);
    }


    // 获取当天在线时长（更加复杂）
    public CompletableFuture<Long> getODailyPlayTime(UUID uuid) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = now.withHour(0).withMinute(0).withSecond(0);
        LocalDateTime endOfDay = startOfDay.plusDays(1);

        String sql = "SELECT SUM(" +
                "CASE " +
                "WHEN join_time >= ? AND (quit_time <= ? OR quit_time IS NULL) THEN " +
                "    TIMESTAMPDIFF(SECOND, GREATEST(join_time, ?), LEAST(IFNULL(quit_time, NOW()), ?)) " +
                "WHEN join_time < ? AND (quit_time > ? OR quit_time IS NULL) THEN " +
                "    TIMESTAMPDIFF(SECOND, ?, LEAST(IFNULL(quit_time, NOW()), ?)) " +
                "END) AS seconds " +
                "FROM " + DataTables.PlayerData.getTableName() + " " +
                "WHERE uuid = ? " +
                "AND (quit_time >= ? OR quit_time IS NULL) " +
                "AND join_time <= ?";

        return databaseManager.executeQuery(sql,
                        startOfDay, endOfDay, startOfDay, endOfDay,  // CASE 1
                        startOfDay, startOfDay, startOfDay, endOfDay, // CASE 2
                        uuid.toString(),
                        startOfDay, endOfDay)
                .thenApply(rs -> {
                    try {
                        return rs.next() ? rs.getLong("seconds") : 0L;
                    } catch (SQLException e) {
                        throw new RuntimeException(e);
                    }
                });
    }

    // 获取本周在线时长
    public CompletableFuture<Long> getWeeklyPlayTime(UUID uuid) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfWeek = now.with(DayOfWeek.MONDAY).withHour(0).withMinute(0).withSecond(0);
        return getPlayTimeInRange(uuid, startOfWeek, now);
    }

    // 获取本月在线时长
    public CompletableFuture<Long> getMonthlyPlayTime(UUID uuid) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfMonth = now.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0);
        return getPlayTimeInRange(uuid, startOfMonth, now);
    }

    // 获取本年在线时长
    public CompletableFuture<Long> getYearlyPlayTime(UUID uuid) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfYear = now.withDayOfYear(1).withHour(0).withMinute(0).withSecond(0);
        return getPlayTimeInRange(uuid, startOfYear, now);
    }


    public CompletableFuture<Long> getPlayTime(UUID uuid, RewardItem.Type range) {
        return switch (range) {
            case Once, Daily -> getDailyPlayTime(uuid);
            case RewardItem.Type.Weekly -> getWeeklyPlayTime(uuid);
            case RewardItem.Type.Monthly -> getMonthlyPlayTime(uuid);
            case RewardItem.Type.Yearly -> getYearlyPlayTime(uuid);
        };
    }

    public CompletableFuture<Long> getPlayTime(UUID uuid, LocalDate date) {
        return getPlayTimeInRange(uuid, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
    }

    public CompletableFuture<Long> getRewardTimes(String rewardId) {
        String sql = "SELECT COUNT(*) AS count FROM " + DataTables.PlayerReward.getTableName() + " WHERE reward_id = ?";
        return databaseManager.executeQuery(sql, rewardId)
                .thenApply(rs -> {
                    try {
                        return rs.next() ? rs.getLong("count") : 0L;
                    } catch (SQLException e) {
                        throw new RuntimeException(e);
                    }
                });
    }

    public CompletableFuture<Map<UUID, Long>> getTopPlayTimes(int limit, TimeRange range) {
        // 根据时间范围确定查询条件
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startTime = switch (range) {
            case DAILY -> now.withHour(0).withMinute(0).withSecond(0);
            case WEEKLY -> now.with(DayOfWeek.MONDAY).withHour(0).withMinute(0).withSecond(0);
            case MONTHLY -> now.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0);
            case YEARLY -> now.withDayOfYear(1).withHour(0).withMinute(0).withSecond(0);
            default -> LocalDate.EPOCH.atStartOfDay();
        };

        String sql = "SELECT uuid, SUM(" +
                "TIMESTAMPDIFF(SECOND, " +
                "GREATEST(join_time, ?), " +  // 取登录时间和范围开始时间的较大值
                "LEAST(IFNULL(quit_time, NOW()), ?)" +  // 取退出时间和当前时间的较小值
                ")) AS seconds " +
                "FROM " + DataTables.PlayerData.getTableName() + " " +
                "WHERE (quit_time >= ? OR quit_time IS NULL) " +  // 退出时间在范围开始时间之后或未退出
                "AND join_time <= ? " +  // 登录时间在当前时间之前
                "GROUP BY uuid " +
                "ORDER BY seconds DESC " +
                "LIMIT ?";

        Logger.debug("SQL: {}", sql);
        Logger.debug("Params: startTime: {}, now: {}, limit: {}", Timestamp.valueOf(startTime), Timestamp.valueOf(now), limit);

        return databaseManager.executeQuery(sql,
                        Timestamp.valueOf(startTime),  // 范围开始时间
                        Timestamp.valueOf(now),        // 当前时间
                        Timestamp.valueOf(startTime),  // 退出时间条件
                        Timestamp.valueOf(now),        // 登录时间条件
                        limit)
                .thenApply(resultSet -> {
                    Map<UUID, Long> result = new LinkedHashMap<>();
                    try {
                        while (resultSet.next()) {
                            UUID uuid = UUID.fromString(resultSet.getString("uuid"));
                            long seconds = resultSet.getLong("seconds");
                            result.put(uuid, seconds);
                        }
                    } catch (SQLException e) {
                        throw new RuntimeException("解析查询结果失败", e);
                    }
                    return result;
                });
    }

    public CompletableFuture<Map<UUID, Long>> getTopPlayTimes(int limit, LocalDate date) {
        // 将 LocalDate 转换为当天的开始和结束时间
        LocalDateTime startOfDay = date.atStartOfDay(); // 当天 00:00:00
        LocalDateTime endOfDay = date.plusDays(1).atStartOfDay(); // 次日 00:00:00

        String sql = "SELECT uuid, " +
                "SUM(TIMESTAMPDIFF(SECOND, " +
                "GREATEST(join_time, ?), " +  // 确保不统计前一天的部分
                "LEAST(IFNULL(quit_time, CURRENT_TIMESTAMP), ?)" +  // 确保不统计后一天的部分
                ")) AS seconds " +
                "FROM " + DataTables.PlayerData.getTableName() + " " +
                "WHERE join_time < ? " +  // 会话开始时间早于当天结束
                "AND (quit_time > ? OR quit_time IS NULL) " +  // 会话结束时间晚于当天开始（或未退出）
                "GROUP BY uuid " +
                "ORDER BY seconds DESC " +
                "LIMIT ?";

        return databaseManager.executeQuery(sql,
                Timestamp.valueOf(startOfDay),  // 参数1: 当天开始时间
                Timestamp.valueOf(endOfDay),    // 参数2: 当天结束时间
                Timestamp.valueOf(endOfDay),     // 参数3: 同参数2（用于join_time条件）
                Timestamp.valueOf(startOfDay),   // 参数4: 同参数1（用于quit_time条件）
                limit
        ).thenApply(resultSet -> {
            Map<UUID, Long> result = new LinkedHashMap<>();
            try {
                while (resultSet.next()) {
                    UUID uuid = UUID.fromString(resultSet.getString("uuid"));
                    long seconds = resultSet.getLong("seconds");
                    result.put(uuid, seconds);
                }
            } catch (SQLException e) {
                throw new RuntimeException("解析查询结果失败", e);
            }
            return result;
        });
    }

    public void setLastReceiveRewardTime(Player player, String rewardId) {
        recordRewardClaim(player.getUniqueId(), rewardId, getOrCachePlayerIp(player));
    }

    public CompletableFuture<Void> recordRewardClaim(UUID uuid, String rewardId, String ip) {
        String sql = "INSERT INTO " + DataTables.PlayerReward.getTableName() + " (uuid, reward_id, ip) VALUES (?, ?, ?)";
        return executeSQLAsync(sql, uuid.toString(), rewardId, ip);
    }

    public CompletableFuture<Timestamp> getLastReceiveRewardTime(UUID uuid, String rewardId) {
        String sql = "SELECT time FROM " + DataTables.PlayerReward.getTableName() +
                " WHERE uuid = ? AND reward_id = ? ORDER BY time DESC LIMIT 1";
        return databaseManager.executeQuery(sql, uuid.toString(), rewardId)
                .thenApply(rs -> readTimestamp(rs, "Failed to get last reward claim time"));
    }

    public CompletableFuture<Timestamp> getLastReceiveRewardTimeByIp(String ip, String rewardId) {
        if (ip == null || ip.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        String sql = "SELECT time FROM " + DataTables.PlayerReward.getTableName() +
                " WHERE ip = ? AND reward_id = ? ORDER BY time DESC LIMIT 1";
        return databaseManager.executeQuery(sql, ip, rewardId)
                .thenApply(rs -> readTimestamp(rs, "Failed to get last reward claim time by IP"));
    }

    public CompletableFuture<Timestamp> getLatestReceiveRewardTime(UUID uuid, String ip, String rewardId) {
        String sql;
        Object[] params;
        if (ip == null || ip.isEmpty()) {
            sql = "SELECT MAX(time) AS time FROM " + DataTables.PlayerReward.getTableName() + " WHERE reward_id = ? AND uuid = ?";
            params = new Object[]{rewardId, uuid.toString()};
        } else {
            sql = "SELECT MAX(time) AS time FROM " + DataTables.PlayerReward.getTableName() + " WHERE reward_id = ? AND (uuid = ? OR ip = ?)";
            params = new Object[]{rewardId, uuid.toString(), ip};
        }
        return databaseManager.executeQuery(sql, params)
                .thenApply(rs -> readTimestamp(rs, "Failed to get latest reward claim time"));
    }

    private Timestamp readTimestamp(ResultSet rs, String errorMessage) {
        try {
            if (rs.next()) {
                return rs.getTimestamp("time");
            }
            return null;
        } catch (SQLException e) {
            throw new RuntimeException(errorMessage, e);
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
    }

    /**
     * 检查玩家是否在线（根据quit_time是否为null判断）
     * @param player 玩家对象
     * @return CompletableFuture<Boolean> true表示在线，false表示离线
     */
    public CompletableFuture<Boolean> isPlayerOnline(Player player) {
        String sql = "SELECT quit_time FROM " + DataTables.PlayerData.getTableName() +
                     " WHERE uuid = ? ORDER BY join_time DESC LIMIT 1";

        return databaseManager.executeQuery(sql, player.getUniqueId().toString())
                .thenApply(rs -> {
                    try {
                        if (rs.next()) {
                            return rs.getTimestamp("quit_time") == null;
                        }
                        return false;
                    } catch (SQLException e) {
                        throw new RuntimeException("检查玩家在线状态失败", e);
                    }
                });
    }

    // 格式化时间为易读字符串
    public String formatDuration(long seconds) {
        long days = TimeUnit.SECONDS.toDays(seconds);
        long hours = TimeUnit.SECONDS.toHours(seconds) % 24;
        long minutes = TimeUnit.SECONDS.toMinutes(seconds) % 60;
        long secs = seconds % 60;

        if (days > 0) {
            return String.format("%d天 %2d小时 %2d分钟 %2d秒", days, hours, minutes, secs);
        } else {
            return String.format("%2d小时 %2d分钟 %2d秒", hours, minutes, secs);
        }
    }


}
