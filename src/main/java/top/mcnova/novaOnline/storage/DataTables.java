package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLTable;
import cc.carm.lib.easysql.api.enums.IndexType;
import cc.carm.lib.easysql.api.table.NamedSQLTable;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public enum DataTables {

    PlayerData(SQLTable.of("player_data", (table) -> {
        table.addAutoIncrementColumn("id", true, true);
        table.addColumn("uuid", "VARCHAR(36) NOT NULL COMMENT '玩家UUID'");
        table.addColumn("join_time", "DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间'");
        table.addColumn("quit_time", "DATETIME NULL COMMENT '退出时间'");
        table.addColumn("last_seen", "DATETIME NULL COMMENT '最后在线时间'");
        table.setIndex(IndexType.INDEX, "uuid_join_quit_index", "uuid", "join_time", "quit_time");
    })),

    RewardLock(SQLTable.of("reward_lock", table ->
            table.addColumn("reward_id", "VARCHAR(255) NOT NULL PRIMARY KEY")
    )),

    PlayerReward(SQLTable.of("player_reward", (table) -> {
        table.addAutoIncrementColumn("id", true, true);
        table.addColumn("uuid", "VARCHAR(36) NOT NULL COMMENT '玩家UUID'");
        table.addColumn("reward_id", "VARCHAR(255) NOT NULL COMMENT '奖励类型'");
        table.addColumn("time", "DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间'");
        table.addColumn("ip", "VARCHAR(45) COMMENT '玩家IP地址'");
        table.addColumn("delivery_state", "VARCHAR(12) NULL COMMENT '发放状态，旧记录为空'");
        table.setIndex(IndexType.INDEX, "uuid_reward_time_index", "uuid", "reward_id", "time");
        table.setIndex(IndexType.INDEX, "ip_reward_time_index", "ip", "reward_id", "time");
    }));

    private final NamedSQLTable table;

    DataTables(NamedSQLTable table) {
        this.table = table;
    }

    public String getTableName() {
        return table.getTableName();
    }

    public NamedSQLTable get() {
        return this.table;
    }

    public static boolean initialize(@NotNull SQLManager manager, @Nullable String tablePrefix, @NotNull JavaPlugin plugin) {
        for (DataTables dataTable : values()) {
            try {
                dataTable.get().create(manager, tablePrefix);
            } catch (SQLException e) {
                plugin.getComponentLogger().error("创建数据表 {} 失败", dataTable.getTableName(), e);
                return false;
            }
        }
        try (Connection connection = manager.getConnection()) {
            migrate(connection, PlayerData.getTableName(), PlayerReward.getTableName());
        } catch (SQLException e) {
            plugin.getComponentLogger().error("更新在线时长或奖励表失败", e);
            return false;
        }
        plugin.getComponentLogger().info(Messages.TableCreateSuccessful.getMessage());
        plugin.getComponentLogger().info(Messages.DatabaseConnectSuccessful.getMessage());
        return true;
    }

    static void migrate(Connection connection, String sessions, String rewards) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            if (columnSize(connection, sessions, "last_seen") == 0) {
                try {
                    statement.executeUpdate("ALTER TABLE " + sessions + " ADD COLUMN last_seen DATETIME NULL");
                } catch (SQLException e) {
                    // 多服同时启动时，另一实例可能已经完成了这次升级。
                    if (columnSize(connection, sessions, "last_seen") == 0) {
                        throw e;
                    }
                }
            }
            if (columnSize(connection, rewards, "delivery_state") == 0) {
                try {
                    statement.executeUpdate("ALTER TABLE " + rewards + " ADD COLUMN delivery_state VARCHAR(12) NULL");
                } catch (SQLException e) {
                    if (columnSize(connection, rewards, "delivery_state") == 0) throw e;
                }
            }
            int ipSize = columnSize(connection, rewards, "ip");
            if (ipSize == 0) {
                statement.executeUpdate("ALTER TABLE " + rewards + " ADD COLUMN ip VARCHAR(45)");
            } else if (ipSize < 45) {
                statement.executeUpdate("ALTER TABLE " + rewards + " MODIFY COLUMN ip VARCHAR(45)");
            }
        }
    }

    private static int columnSize(Connection connection, String table, String column) throws SQLException {
        try (ResultSet columns = connection.getMetaData().getColumns(connection.getCatalog(), null, table, column)) {
            while (columns.next()) {
                if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                        && column.equalsIgnoreCase(columns.getString("COLUMN_NAME"))) {
                    return columns.getInt("COLUMN_SIZE");
                }
            }
            return 0;
        }
    }

}
