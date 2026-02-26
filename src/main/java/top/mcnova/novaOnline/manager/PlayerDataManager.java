package top.mcnova.novaOnline.manager;

import cc.carm.lib.easysql.api.SQLQuery;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.DataTables;
import top.mcnova.novaOnline.storage.DatabaseManager;
import top.mcnova.novaOnline.util.Logger;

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

    private final Map<UUID, String> playerIpCache = new ConcurrentHashMap<>();

    public PlayerDataManager(Main plugin) {
        this.plugin = plugin;
        databaseManager = plugin.getDatabaseManager();
    }

    public boolean isTotalPlayTimeCached(Player player) {
        return totalPlayTimeCache.containsKey(player.getUniqueId());
    }

    public long getCachedTotalPlayTime(Player player) {
        return totalPlayTimeCache.get(player.getUniqueId());
    }

    // 获取带缓存的在线时长
    public CompletableFuture<Long> getCachedTotalPlayTimeOrRefresh(Player player) {
        Long cached = totalPlayTimeCache.get(player.getUniqueId());
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }
        return refreshTotalPlayTimeCache(player);
    }

    // 刷新缓存
    public CompletableFuture<Long> refreshTotalPlayTimeCache(Player player) {
        UUID uuid = player.getUniqueId();
        return getTotalPlayTime(uuid)
                .thenApply(seconds -> {
                    totalPlayTimeCache.put(uuid, seconds);
                    Logger.debug("已缓存玩家 {} 的总在线时长: {} 秒", player.getName(), seconds);
                    return seconds;
                }).exceptionally(e -> {
                    Logger.error("获取玩家在线时长失败: " + e.getMessage(), e);
                    return null;
                });
    }

    // 清除缓存（玩家退出时调用）
    public void clearPlayTimeCache(UUID uuid) {
        totalPlayTimeCache.remove(uuid);
    }

    public void updatePlayerIp(Player player) {
        Logger.debug("正在更新玩家 {} 的 IP 地址", player.getName());
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String hostName = getPlayerIP(player);
            playerIpCache.put(player.getUniqueId(), hostName);
            Logger.debug("已缓存玩家 {} 的 IP 地址: {}", player.getName(), hostName);
        });
    }

    private String getPlayerIP(Player player) {
        try {
            InetSocketAddress address = player.getAddress();
            if (address == null) {
                return null;
            }
            return address.getHostName();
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

    // 记录玩家登录
    public void recordLogin(Player player) {
        DataTables.PlayerData.get().createInsert().setColumnNames("uuid").setParams(player.getUniqueId().toString()).executeAsync();
    }

    // 记录玩家登出
    public void recordLogout(Player player) {
//        String sql = "UPDATE nova_online_player_logs SET quit_time = NOW(), is_online = 0 " +
//                "WHERE uuid = ? AND is_online = 1 ORDER BY join_time DESC LIMIT 1";
//        try (Connection conn = getConnection();
//             PreparedStatement stmt = conn.prepareStatement(sql)) {
//            stmt.setString(1, uuid.toString());
//            stmt.executeUpdate();
//        } catch (SQLException e) {
//            e.printStackTrace();
//        }
        DataTables.PlayerData.get().createUpdate().addColumnValue("quit_time", new Timestamp(System.currentTimeMillis()))
                .addCondition("uuid", player.getUniqueId().toString()).addCondition("quit_time", null).setLimit(1).build().executeAsync();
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
//        AtomicLong totalSeconds = new AtomicLong();

//        databaseManager.getSqlManager().createQuery().withPreparedSQL(sql)
//                .setParams(uuid.toString(), Timestamp.valueOf(start).getTime(), Timestamp.valueOf(end).getTime()).executeFuture(success -> {
//                    if (success.getResultSet().next()) {
//                        long totalSeconds1 = success.getResultSet().getLong("total_seconds");
//                        plugin.getSLF4JLogger().warn("totalSeconds: {}", totalSeconds1);
//                        totalSeconds.set(totalSeconds1);
//                    }
//                });
        // 显式关闭资源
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
//
//        future.thenAccept(totalSeconds1 -> {
//            plugin.getSLF4JLogger().warn("totalSeconds: {}", totalSeconds1);
//            totalSeconds.set(totalSeconds1);
//        }).exceptionally(e -> {
//            plugin.getSLF4JLogger().error("Query failed", e);
//            return null;
//        });

//        future.thenAccept(resultSet -> {
//            try {
//                if (resultSet.next()) {
//                    long totalSeconds1 = resultSet.getLong("total_seconds");
//                    plugin.getSLF4JLogger().warn("totalSeconds: {}", totalSeconds1);
//                    totalSeconds.set(totalSeconds1);
//                }
//            } catch (SQLException e) {
//                throw new RuntimeException(e);
//            }
//        });
//        return totalSeconds.get();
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
        CompletableFuture<Long> playTimeInRange = getPlayTimeInRange(uuid, startOfWeek, now);
        return playTimeInRange;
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
            case Once -> null;
            case RewardItem.Type.Daily -> getDailyPlayTime(uuid);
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
        String ip = player.getAddress().getHostName();
        DataTables.PlayerReward.get().createInsert().setColumnNames("uuid", "reward_id", "ip")
                .setParams(player.getUniqueId().toString(), rewardId, ip).executeAsync();
    }

    public CompletableFuture<Date> getLastReceiveRewardTime(UUID uuid, String rewardId) {
        return DataTables.PlayerReward.get().createQuery()
                .selectColumns("time")
                .addCondition("uuid", uuid.toString())
                .addCondition("reward_id", rewardId)
                .orderBy("time", false)
                .setLimit(1)
                .build().executeFuture(SQLQuery::getResultSet)
                .thenApply(rs -> {
                    try {
                        if (rs.next()) {
                            return rs.getDate("time");
                        }
                        return null;
                    } catch (SQLException e) {
                        throw new RuntimeException("Failed to get last reward claim time", e);
                    }
                });
    }

    public CompletableFuture<Date> getLastReceiveRewardTimeByIp(String ip, String rewardId) {
        return DataTables.PlayerReward.get().createQuery()
                .selectColumns("time")
                .addCondition("ip", ip)
                .addCondition("reward_id", rewardId)
                .orderBy("time", false)
                .setLimit(1)
                .build().executeFuture(SQLQuery::getResultSet)
                .thenApply(rs -> {
                    try {
                        if (rs.next()) {
                            return rs.getDate("time");
                        }
                        return null;
                    } catch (SQLException e) {
                        throw new RuntimeException("Failed to get last reward claim time by IP", e);
                    }
                });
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
            for (TimeRange range : values()) {
                if (range.name().equalsIgnoreCase(name)) {
                    return range;
                }
            }
            return TOTAL;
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
