package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLTable;
import cc.carm.lib.easysql.api.enums.IndexType;
import cc.carm.lib.easysql.api.table.NamedSQLTable;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

import java.sql.SQLException;

public enum DataTables {

    PlayerData(SQLTable.of("player_data", (table) -> {
        table.addAutoIncrementColumn("id", true, true);
        table.addColumn("uuid", "VARCHAR(36) NOT NULL COMMENT '玩家UUID'");
        table.addColumn("join_time", "DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间'");
        table.addColumn("quit_time", "DATETIME NULL COMMENT '退出时间'");
        table.setIndex(IndexType.INDEX, "uuid_join_quit_index", "uuid", "join_time", "quit_time");
    })),

    PlayerReward(SQLTable.of("player_reward", (table) -> {
        table.addAutoIncrementColumn("id", true, true);
        table.addColumn("uuid", "VARCHAR(36) NOT NULL COMMENT '玩家UUID'");
        table.addColumn("reward_id", "VARCHAR(255) NOT NULL COMMENT '奖励类型'");
//        table.addColumn("type", "VARCHAR(16) NOT NULL COMMENT '奖励类型'");
        table.addColumn("time", "DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间'");
        table.addColumn("ip", "VARCHAR(45) COMMENT '玩家IP地址'");
        table.setIndex(IndexType.INDEX, "uuid_reward_time_index", "uuid", "reward_id", "time");
        table.setIndex(IndexType.INDEX, "ip_reward_time_index", "ip", "reward_id", "time");
    }));

//    USER(SQLTable.of("user", (table) -> {
//        table.addAutoIncrementColumn("id", NumberType.INT, true, true);
//        table.addColumn("uuid", "VARCHAR(32) NOT NULL UNIQUE KEY");
//        table.addColumn("username", "VARCHAR(16) NOT NULL");
//        table.addColumn("age", "TINYINT NOT NULL DEFAULT 1");
//        table.addColumn("email", "VARCHAR(32)");
//        table.addColumn("phone", "VARCHAR(16)");
//        table.addColumn("registerTime", "DATETIME NOT NULL");
//        table.setIndex("username", IndexType.UNIQUE_KEY); // 添加唯一索引
//        table.setIndex(IndexType.INDEX, "contact", "email", "phone"); //添加联合索引 (示例)
//    }));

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
        boolean success = true;
        for (DataTables dataTable : values()) {
            try {
                dataTable.get().create(manager, tablePrefix);
                plugin.getComponentLogger().info(Messages.TableCreateSuccessful.getMessage());
            } catch (SQLException e) {
                success = false;
                if (MainConfigFile.Debug_Mode.getOrDefault()) {
                    e.printStackTrace();
                }
                plugin.getComponentLogger().error(Messages.DatabaseConnectFailed.getMessage());
            }
        }

        if (success) {
            try {
                manager.executeSQL("ALTER TABLE " + PlayerReward.getTableName() + " MODIFY COLUMN ip VARCHAR(45) COMMENT '玩家IP地址'");
            } catch (Exception e) {
                if (MainConfigFile.Debug_Mode.getOrDefault()) {
                    e.printStackTrace();
                }
                plugin.getComponentLogger().warn("无法自动更新玩家IP字段长度，请确认 {}.ip 为 VARCHAR(45)", PlayerReward.getTableName());
            }
            plugin.getComponentLogger().info(Messages.DatabaseConnectSuccessful.getMessage());
        }
        return success;
    }

}