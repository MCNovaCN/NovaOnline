package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLQuery;
import cc.carm.plugin.minesql.MineSQL;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.sql.ResultSet;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public class DatabaseManager {
    private final Main plugin;
    private final SQLManager sqlManager;

    public DatabaseManager(Main plugin) {
        this.plugin = plugin;
//        Optional<? extends SQLManager> optionalSQLManager = MineSQL.getRegistry().getOptional(MainConfigFile.Database_Name.getOrDefault());
//        if (optionalSQLManager.isEmpty()) {
//            plugin.getComponentLogger().error(Messages.DatabaseConnectFailed.getMessage());
//            plugin.setEnabled(false);
//            return;
//        }
//        sqlManager = optionalSQLManager.get();
        sqlManager = MineSQL.getRegistry().get(MainConfigFile.Database_Name.getOrDefault());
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
