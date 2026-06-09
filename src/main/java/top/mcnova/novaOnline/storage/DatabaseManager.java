package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.EasySQL;
import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLQuery;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.sql.ResultSet;
import java.util.concurrent.CompletableFuture;

public class DatabaseManager {
    private final Main plugin;
    private final SQLManager sqlManager;
    private final boolean available;

    public DatabaseManager(Main plugin) {
        this.plugin = plugin;
        String driver = MainConfigFile.Database_Driver.getOrDefault();
        String url = MainConfigFile.Database_URL.getOrDefault();
        String username = MainConfigFile.Database_Username.getOrDefault();
        String password = MainConfigFile.Database_Password.getOrDefault();

        SQLManager manager = EasySQL.createManager(driver, url, username, password);
        if (manager == null) {
            plugin.getComponentLogger().error(Messages.DatabaseConnectFailed.getMessage());
            sqlManager = null;
            available = false;
            return;
        }

        sqlManager = manager;
        String tablePrefix = MainConfigFile.Table_Prefix.getOrDefault();
        available = DataTables.initialize(sqlManager, tablePrefix, plugin);
    }

    public boolean isAvailable() {
        return available && sqlManager != null;
    }

    public CompletableFuture<ResultSet> executeQuery(String sql, Object... params) {
        if (!isAvailable()) {
            return CompletableFuture.failedFuture(new IllegalStateException("数据库未连接"));
        }
        return sqlManager.createQuery().withPreparedSQL(sql).setParams(params).executeFuture(SQLQuery::getResultSet);
    }

    public void executeSQL(String sql, Object... params) {
        if (!isAvailable()) {
            throw new IllegalStateException("数据库未连接");
        }
        sqlManager.executeSQL(sql, params);
    }

    public SQLManager getSqlManager() {
        return sqlManager;
    }
}
