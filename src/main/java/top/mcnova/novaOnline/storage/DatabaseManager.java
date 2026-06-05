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

    public DatabaseManager(Main plugin) {
        this.plugin = plugin;
        String driver = MainConfigFile.Database_Driver.getOrDefault();
        String url = MainConfigFile.Database_URL.getOrDefault();
        String username = MainConfigFile.Database_Username.getOrDefault();
        String password = MainConfigFile.Database_Password.getOrDefault();

        sqlManager = EasySQL.createManager(driver, url, username, password);
        if (sqlManager == null) {
            plugin.getComponentLogger().error(Messages.DatabaseConnectFailed.getMessage());
            return;
        }
        String tablePrefix = MainConfigFile.Table_Prefix.getOrDefault();
        DataTables.initialize(sqlManager, tablePrefix, plugin);
    }

    public CompletableFuture<ResultSet> executeQuery(String sql, Object... params) {
        return sqlManager.createQuery().withPreparedSQL(sql).setParams(params).executeFuture(SQLQuery::getResultSet);
    }

    public void executeSQL(String sql, Object... params) {
        sqlManager.executeSQL(sql, params);
    }

    public SQLManager getSqlManager() {
        return sqlManager;
    }
}
