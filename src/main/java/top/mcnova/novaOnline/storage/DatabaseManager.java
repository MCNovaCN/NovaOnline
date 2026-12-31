package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.EasySQL;
import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.beecp.BeeDataSourceConfig;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class DatabaseManager {

    private final SQLManager sqlManager;
    // EasySQL 的 4 个工作线程专供会话写入和发放确认，慢查询不能占用这些线程。
    private final ExecutorService readers = workers("read", 4, 128);
    private final ExecutorService claims = workers("claim", 2, 64);
    private volatile boolean available;

    private static ExecutorService workers(String name, int count, int capacity) {
        return new ThreadPoolExecutor(count, count, 0L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(capacity),
                Thread.ofPlatform().daemon().name("NovaOnline-" + name + "-", 1).factory());
    }

    DatabaseManager(SQLManager manager) {
        sqlManager = manager;
        available = true;
    }

    public DatabaseManager(Main plugin) {
        SQLManager manager;
        try {
            BeeDataSourceConfig config = new BeeDataSourceConfig(
                    MainConfigFile.Database_Driver.getOrDefault(),
                    MainConfigFile.Database_URL.getOrDefault(),
                    MainConfigFile.Database_Username.getOrDefault(),
                    MainConfigFile.Database_Password.getOrDefault()
            );
            config.setMaxActive(10);
            config.setMaxWait(3000L);
            manager = EasySQL.createManager(config);
        } catch (Exception e) {
            plugin.getComponentLogger().error(Messages.DatabaseConnectFailed.getMessage(), e);
            sqlManager = null;
            available = false;
            return;
        }

        sqlManager = manager;
        available = DataTables.initialize(sqlManager, MainConfigFile.Table_Prefix.getOrDefault(), plugin);
    }

    public boolean isAvailable() {
        return available && sqlManager != null;
    }

    /**
     * ResultSet 只在查询作用域内有效，映射必须在 mapper 内完成。
     */
    public <T> CompletableFuture<T> query(String sql, ResultSetMapper<T> mapper, Object... params) {
        return submit(readers, connection -> query(connection, sql, mapper, params));
    }

    public static <T> T query(Connection connection, String sql, ResultSetMapper<T> mapper, Object... params)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(5);
            applyParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapper.map(resultSet);
            }
        }
    }

    public CompletableFuture<Integer> update(String sql, Object... params) {
        return withConnection(connection -> update(connection, sql, params));
    }

    public static int update(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(5);
            applyParams(statement, params);
            return statement.executeUpdate();
        }
    }

    public static long insert(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setQueryTimeout(5);
            applyParams(statement, params);
            statement.executeUpdate();
            try (ResultSet ids = statement.getGeneratedKeys()) {
                if (!ids.next()) {
                    throw new SQLException("插入记录后未返回自增 ID");
                }
                return ids.getLong(1);
            }
        }
    }

    public <T> CompletableFuture<T> transaction(SqlTask<T> task) {
        return submit(claims, connection -> {
            connection.setAutoCommit(false);
            boolean reset = true;
            try {
                T result = task.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException | Error e) {
                try {
                    connection.rollback();
                } catch (SQLException failure) {
                    // 回滚失败后不能切回自动提交，否则可能提交部分写入。
                    reset = false;
                    e.addSuppressed(failure);
                    try {
                        connection.abort(Runnable::run);
                    } catch (SQLException abortFailure) {
                        e.addSuppressed(abortFailure);
                    }
                }
                throw e;
            } finally {
                if (reset) connection.setAutoCommit(true);
            }
        });
    }

    public void close() {
        available = false;
        readers.shutdown();
        claims.shutdown();
        if (sqlManager != null) {
            EasySQL.shutdownManager(sqlManager);
        }
    }

    public <T> CompletableFuture<T> withConnection(SqlTask<T> task) {
        return submit(sqlManager == null ? null : sqlManager.getExecutorPool(), task);
    }

    private <T> CompletableFuture<T> submit(ExecutorService executor, SqlTask<T> task) {
        if (!isAvailable()) {
            return CompletableFuture.failedFuture(new IllegalStateException("数据库未连接"));
        }
        try {
            return CompletableFuture.supplyAsync(() -> {
                if (!isAvailable()) throw new IllegalStateException("数据库正在关闭");
                try (Connection connection = sqlManager.getConnection()) {
                    return task.run(connection);
                } catch (SQLException e) {
                    throw new CompletionException(e);
                }
            }, executor);
        } catch (RejectedExecutionException busy) {
            return CompletableFuture.failedFuture(new RejectedExecutionException("数据库请求过多，请稍后重试"));
        }
    }

    private static void applyParams(PreparedStatement statement, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            statement.setObject(i + 1, params[i]);
        }
    }

    @FunctionalInterface
    public interface ResultSetMapper<T> {
        T map(ResultSet resultSet) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlTask<T> {
        T run(Connection connection) throws SQLException;
    }
}
