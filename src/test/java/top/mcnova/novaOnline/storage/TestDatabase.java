package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.EasySQL;
import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.beecp.BeeDataSourceConfig;

import java.sql.SQLException;
import java.util.UUID;

public final class TestDatabase {
    public static DatabaseManager create() throws SQLException {
        var config = new BeeDataSourceConfig("org.h2.Driver",
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=10000", "sa", "");
        config.setMaxActive(10);
        SQLManager manager = EasySQL.createManager(config);
        for (DataTables table : DataTables.values()) {
            table.get().create(manager, "test_");
        }
        return new DatabaseManager(manager);
    }
}
