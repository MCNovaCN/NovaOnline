package top.mcnova.novaOnline.manager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import top.mcnova.novaOnline.menu.model.RewardItem;
import top.mcnova.novaOnline.storage.DatabaseManager;
import top.mcnova.novaOnline.storage.TestDatabase;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static top.mcnova.novaOnline.menu.model.RewardStatus.*;

@Timeout(20)
class PlayerDataManagerTest {
    private DatabaseManager db;
    private PlayerDataManager data;
    private final UUID uuid = UUID.randomUUID();
    private final String ip = "203.0.113.20";

    @BeforeEach
    void open() throws SQLException {
        db = TestDatabase.create();
        data = new PlayerDataManager(db);
    }

    @AfterEach
    void close() {
        if (db != null) db.close();
    }

    private RewardItem reward(RewardItem.Type type, long seconds) {
        return new RewardItem(type.name(), 0, type, null, null, seconds, null, Map.of(), Map.of());
    }

    private void session(LocalDateTime join, LocalDateTime quit, LocalDateTime heartbeat) {
        db.update("INSERT INTO test_player_data (uuid, join_time, quit_time, last_seen) VALUES (?, ?, ?, ?)",
                uuid.toString(), join, quit, heartbeat).join();
    }

    @Test
    void dailyRankingClipsBothEndsAndNeverCountsFutureTime() {
        LocalDate day = LocalDate.now().minusDays(3);
        LocalDateTime start = day.atStartOfDay();
        session(start.minusMinutes(5), start.plusMinutes(10), null);
        session(start.plusHours(23), start.plusDays(1).plusMinutes(10), null);
        assertEquals(Map.of(uuid, 4200L), data.getTopPlayTimes(5, day).join());
        assertTrue(data.getTopPlayTimes(5, LocalDate.now().plusDays(1)).join().isEmpty());
    }

    @Test
    void staleSessionsStopAtHeartbeatAndLegacyOrphansDoNotGrow() {
        LocalDateTime start = LocalDate.now().minusDays(2).atStartOfDay();
        session(start, null, start.plusMinutes(10));
        session(start.minusDays(1), null, null);
        assertEquals(600L, data.getTotalPlayTime(uuid).join());
        assertEquals(0L, data.getDailyPlayTime(uuid).join());
        assertTrue(data.getTopPlayTimes(10, PlayerDataManager.TimeRange.DAILY).join().isEmpty());
    }

    @Test
    void rapidReconnectAndShutdownCloseEachSessionAndRejectStaleCache() {
        PlayerSessions sessions = new PlayerSessions(db, "test_player_data");
        sessions.login(uuid);
        var late = new CompletableFuture<Long>();
        var refresh = sessions.refresh(uuid, () -> late);
        sessions.logout(uuid);
        sessions.login(uuid);
        sessions.refresh(uuid, () -> CompletableFuture.completedFuture(12L)).join();
        late.complete(999L);
        refresh.join();
        assertTrue(sessions.cached(uuid) < 999L);
        sessions.heartbeat().join();
        sessions.closeAll().join();
        assertNull(sessions.cached(uuid));
        assertEquals(2, db.query("SELECT COUNT(*) FROM test_player_data WHERE quit_time IS NOT NULL",
                rows -> { rows.next(); return rows.getInt(1); }).join());
    }

    @Test
    void onceUsesLifetimeAndDailyRechecksCurrentPeriod() {
        LocalDateTime yesterday = LocalDate.now().minusDays(1).atStartOfDay();
        session(yesterday, yesterday.plusHours(2), null);
        RewardItem once = reward(RewardItem.Type.Once, 7200);
        RewardItem daily = reward(RewardItem.Type.Daily, 1);
        assertEquals(Map.of(once, CAN_CLAIM, daily, CANNOT_CLAIM),
                data.rewardStatuses(uuid, ip, List.of(once, daily)).join());
        assertEquals(CANNOT_CLAIM, data.tryClaim(uuid, ip, daily).join().status());
        assertEquals(CAN_CLAIM, data.tryClaim(uuid, ip, once).join().status());
        assertEquals(ALREADY_CLAIMED, data.tryClaim(uuid, "203.0.113.21", once).join().status());
    }

    @Test
    void unrelatedPlayerCanClaimWhileTheOldGlobalRewardRowIsLocked() throws Exception {
        var ready = new CompletableFuture<Void>();
        var release = new CompletableFuture<Void>();
        var blocker = db.transaction(connection -> {
            DatabaseManager.update(connection, "INSERT INTO test_reward_lock VALUES ('Daily')");
            ready.complete(null);
            release.join();
            return null;
        });
        try {
            ready.get(5, java.util.concurrent.TimeUnit.SECONDS);
            var claim = data.tryClaim(uuid, ip, reward(RewardItem.Type.Daily, 0));
            assertEquals(CAN_CLAIM, claim.get(2, java.util.concurrent.TimeUnit.SECONDS).status());
        } finally {
            release.complete(null);
            blocker.join();
        }
    }

    @Test
    void sameIpHasOneWinnerAndCancellationOnlyRemovesThatClaim() {
        RewardItem reward = reward(RewardItem.Type.Daily, 0);
        var claims = IntStream.range(0, 12).mapToObj(i -> data.tryClaim(UUID.randomUUID(), ip, reward)).toList();
        var winners = claims.stream().map(CompletableFuture::join).filter(c -> c.status() == CAN_CLAIM).toList();
        assertEquals(1, winners.size());
        assertEquals(CAN_CLAIM, data.tryClaim(uuid, "203.0.113.21", reward).join().status());
        data.cancelUndelivered(winners.getFirst()).join();
        assertEquals(ALREADY_CLAIMED, data.tryClaim(uuid, ip, reward).join().status());
        assertEquals(CAN_CLAIM, data.tryClaim(UUID.randomUUID(), ip, reward).join().status());
    }

    @Test
    void deliveryCannotBeCancelledAfterSuccessOrPartialFailure() {
        for (boolean success : new boolean[]{true, false}) {
            var reward = reward(success ? RewardItem.Type.Once : RewardItem.Type.Daily, 0);
            var claim = data.tryClaim(uuid, ip, reward).join();
            assertEquals("pending", deliveryState(claim.id()));
            data.finishDelivery(claim, success).join();
            assertThrows(java.util.concurrent.CompletionException.class, () -> data.cancelUndelivered(claim).join());
            assertEquals(success ? "delivered" : "review", deliveryState(claim.id()));
            assertEquals(ALREADY_CLAIMED, data.tryClaim(uuid, ip, reward).join().status());
        }
    }

    private String deliveryState(long id) {
        return db.query("SELECT delivery_state FROM test_player_reward WHERE id = ?",
                rows -> { assertTrue(rows.next()); return rows.getString(1); }, id).join();
    }

    @Test
    void simultaneousClaimsFromDifferentAddressesHaveOneWinnerPerAccount() {
        var reward = reward(RewardItem.Type.Daily, 0);
        var requests = IntStream.range(0, 48)
                .mapToObj(i -> data.tryClaim(uuid, "203.0.113." + (i + 1), reward)).toList();
        var results = requests.stream().map(CompletableFuture::join).toList();
        assertEquals(1, results.stream().filter(result -> result.status() == CAN_CLAIM).count());
        assertEquals(47, results.stream().filter(result -> result.status() == ALREADY_CLAIMED).count());
    }

    @Test
    void unrelatedPlayersReceiveIndependentRewards() {
        var reward = reward(RewardItem.Type.Daily, 0);
        var requests = IntStream.range(0, 48)
                .mapToObj(i -> data.tryClaim(UUID.randomUUID(), "203.0.113." + (i + 1), reward)).toList();
        requests.forEach(request -> assertEquals(CAN_CLAIM, request.join().status()));
    }

    @Test
    void shutdownFlushesBothBatchesAndInflightLogins() {
        var sessions = new PlayerSessions(db, "test_player_data");
        for (int i = 0; i < 520; i++) {
            UUID player = UUID.randomUUID();
            sessions.login(player);
            sessions.refresh(player, () -> CompletableFuture.completedFuture(0L)).join();
        }
        sessions.heartbeat().join();
        assertEquals(520, db.query("SELECT COUNT(*) FROM test_player_data WHERE last_seen IS NOT NULL",
                rows -> { rows.next(); return rows.getInt(1); }).join());
        for (int i = 0; i < 30; i++) sessions.login(UUID.randomUUID());
        sessions.closeAll().join();
        assertEquals(550, db.query("SELECT COUNT(*) FROM test_player_data WHERE quit_time >= join_time",
                rows -> { rows.next(); return rows.getInt(1); }).join());
    }

    @Test
    void allPeriodsMatchStandaloneQueriesAndRankingPagesKeepTheirOrder() {
        LocalDateTime day = LocalDate.now().minusDays(1).atStartOfDay();
        session(day.minusHours(1), day.plusHours(1), null);
        session(day.minusMonths(2), day.minusMonths(2).plusMinutes(10), null);
        var stats = data.getStats(uuid).join();
        assertEquals(data.getDailyPlayTime(uuid).join(), stats.daily());
        assertEquals(data.getWeeklyPlayTime(uuid).join(), stats.weekly());
        assertEquals(data.getMonthlyPlayTime(uuid).join(), stats.monthly());
        assertEquals(data.getYearlyPlayTime(uuid).join(), stats.yearly());
        assertEquals(7800, stats.total());
        UUID second = UUID.randomUUID();
        db.update("INSERT INTO test_player_data (uuid, join_time, quit_time) VALUES (?, ?, ?)",
                second.toString(), day, day.plusMinutes(2)).join();
        var first = data.getTopPlayTimes(1, PlayerDataManager.TimeRange.TOTAL).join();
        assertEquals(Map.of(uuid, 7800L), first);
        assertThrows(UnsupportedOperationException.class, first::clear);
        var both = data.getTopPlayTimes(2, PlayerDataManager.TimeRange.TOTAL).join();
        assertEquals(List.of(uuid, second), List.copyOf(both.keySet()));
    }

    @Test
    void overlappingRefreshesShareTheSameSnapshotQuery() {
        var sessions = new PlayerSessions(db, "test_player_data");
        sessions.login(uuid);
        var result = new CompletableFuture<Long>();
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var requests = IntStream.range(0, 200).mapToObj(i -> sessions.refresh(uuid, () -> {
            calls.incrementAndGet();
            return result;
        })).toList();
        result.complete(123L);
        requests.forEach(request -> assertEquals(123L, request.join()));
        assertEquals(1, calls.get());
        sessions.closeAll().join();
    }

    @Test
    void mondayResetsWeeklyRewardEvenAcrossCalendarYears() {
        RewardItem weekly = reward(RewardItem.Type.Weekly, 0);
        Timestamp claimed = Timestamp.valueOf("2025-12-29 00:00:00");
        assertEquals(ALREADY_CLAIMED, weekly.resolveStatus(0, claimed, LocalDateTime.of(2026, 1, 4, 23, 59)));
        assertEquals(CAN_CLAIM, weekly.resolveStatus(0, claimed, LocalDateTime.of(2026, 1, 5, 0, 0)));
    }
}
