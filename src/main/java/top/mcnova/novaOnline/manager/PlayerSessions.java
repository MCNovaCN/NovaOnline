package top.mcnova.novaOnline.manager;

import top.mcnova.novaOnline.storage.DatabaseManager;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** 登录和退出由主线程按事件顺序提交，数据库回调只写入所属会话的缓存。 */
final class PlayerSessions {
    private final DatabaseManager database;
    private final String table;
    private final Map<UUID, Session> online = new HashMap<>();
    private final Map<UUID, CompletableFuture<Void>> closing = new HashMap<>();

    PlayerSessions(DatabaseManager database, String table) {
        this.database = database;
        this.table = table;
    }

    synchronized void login(UUID uuid) {
        if (online.containsKey(uuid)) {
            logout(uuid);
        }
        Timestamp joined = now();
        CompletableFuture<Void> previous = closing.getOrDefault(uuid, CompletableFuture.completedFuture(null));
        CompletableFuture<Long> id = previous.handle((ignored, error) -> null)
                .thenCompose(ignored -> database.withConnection(connection -> DatabaseManager.insert(connection,
                        "INSERT INTO " + table + " (uuid, join_time, last_seen) VALUES (?, ?, ?)",
                        uuid.toString(), joined, joined)));
        online.put(uuid, new Session(id));
    }

    synchronized CompletableFuture<Void> logout(UUID uuid) {
        Session session = online.remove(uuid);
        if (session == null) {
            return closing.getOrDefault(uuid, CompletableFuture.completedFuture(null));
        }
        Timestamp quit = now();
        CompletableFuture<Void> write = session.id.thenCompose(id -> database.update(
                "UPDATE " + table + " SET quit_time = ? WHERE id = ? AND quit_time IS NULL", quit, id))
                .thenAccept(count -> {
                    if (count != 1) {
                        throw new IllegalStateException("无法关闭玩家会话：" + uuid);
                    }
                });
        closing.put(uuid, write);
        write.whenComplete((ignored, error) -> {
            synchronized (this) {
                closing.remove(uuid, write);
            }
        });
        return write;
    }

    synchronized CompletableFuture<Void> closeAll() {
        var pending = new ArrayList<>(closing.values());
        Timestamp quit = now();
        List<Long> ids = new ArrayList<>();
        for (UUID uuid : List.copyOf(online.keySet())) {
            Session session = online.get(uuid);
            if (session.id.state() == Future.State.SUCCESS) {
                ids.add(session.id.resultNow());
                online.remove(uuid);
            } else {
                // 登录尚未写入的玩家仍须等待其自增 ID。
                pending.add(logout(uuid));
            }
        }
        for (int start = 0; start < ids.size(); start += 256) {
            var batch = ids.subList(start, Math.min(start + 256, ids.size()));
            int expected = batch.size();
            pending.add(updateBatch("quit_time = ?", quit, batch).thenAccept(count -> {
                if (count != expected) throw new IllegalStateException("关服会话写入条数不匹配：" + count + "/" + expected);
            }));
        }
        return CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new));
    }

    synchronized CompletableFuture<Integer> heartbeat() {
        List<Long> ids = online.values().stream().map(session -> session.id)
                .filter(future -> future.state() == Future.State.SUCCESS)
                .map(CompletableFuture::resultNow).toList();
        if (ids.isEmpty()) {
            return CompletableFuture.completedFuture(0);
        }
        return updateBatch("last_seen = GREATEST(last_seen, ?)", now(), ids);
    }

    private CompletableFuture<Integer> updateBatch(String assignment, Timestamp time, List<Long> ids) {
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        var params = new ArrayList<Object>();
        params.add(time);
        params.addAll(ids);
        return database.update("UPDATE " + table + " SET " + assignment + " "
                + "WHERE quit_time IS NULL AND id IN (" + placeholders + ")", params.toArray());
    }

    synchronized CompletableFuture<Long> refresh(UUID uuid, Supplier<CompletableFuture<Long>> query) {
        Session session = online.get(uuid);
        if (session == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("玩家已离线"));
        }
        if (session.refresh != null && !session.refresh.isDone()) return session.refresh.copy();
        session.refresh = session.id.thenCompose(id -> query.get()).thenApply(seconds -> {
            session.snapshot = new Snapshot(seconds, System.nanoTime());
            return seconds;
        });
        return session.refresh.copy();
    }

    synchronized Long cached(UUID uuid) {
        Session session = online.get(uuid);
        Snapshot snapshot = session == null ? null : session.snapshot;
        return snapshot == null ? null : snapshot.seconds
                + TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - snapshot.capturedAt);
    }

    private static Timestamp now() {
        return Timestamp.valueOf(LocalDateTime.now().withNano(0));
    }

    private static final class Session {
        final CompletableFuture<Long> id;
        CompletableFuture<Long> refresh;
        volatile Snapshot snapshot;

        Session(CompletableFuture<Long> id) {
            this.id = id;
        }
    }

    private record Snapshot(long seconds, long capturedAt) {}
}
