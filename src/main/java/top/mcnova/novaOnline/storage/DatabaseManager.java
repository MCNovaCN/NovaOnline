package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.EasySQL;
import cc.carm.lib.easysql.api.SQLManager;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class DatabaseManager {

    private final SQLManager sqlManager;
    private final boolean available;

    public DatabaseManager(Main plugin) {
        SQLManager manager;
        try {
            manager = EasySQL.createManager(
                    MainConfigFile.Database_Driver.getOrDefault(),
                    MainConfigFile.Database_URL.getOrDefault(),
                    MainConfigFile.Database_Username.getOrDefault(),
                    MainConfigFile.Database_Password.getOrDefault()
            );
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
        return runAsync(() -> {
            try (Connection connection = sqlManager.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                applyParams(statement, params);
                try (ResultSet resultSet = statement.executeQuery()) {
                    return mapper.map(resultSet);
                }
            }
        });
    }

    public CompletableFuture<Integer> update(String sql, Object... params) {
        return runAsync(() -> {
            try (Connection connection = sqlManager.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                applyParams(statement, params);
                return statement.executeUpdate();
            }
        });
    }

    public void close() {
        if (sqlManager != null) {
            EasySQL.shutdownManager(sqlManager);
        }
    }

    private <T> CompletableFuture<T> runAsync(SqlTask<T> task) {
        if (!isAvailable()) {
            return CompletableFuture.failedFuture(new IllegalStateException("数据库未连接"));
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                return task.run();
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        }, sqlManager.getExecutorPool());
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
    private interface SqlTask<T> {
        T run() throws SQLException;
    }
}
