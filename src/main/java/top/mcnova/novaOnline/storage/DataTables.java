package top.mcnova.novaOnline.storage;

import cc.carm.lib.easysql.api.SQLManager;
import cc.carm.lib.easysql.api.SQLTable;
import cc.carm.lib.easysql.api.enums.IndexType;
import cc.carm.lib.easysql.api.table.NamedSQLTable;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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
        table.addColumn("time", "DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间'");
        table.addColumn("ip", "VARCHAR(45) COMMENT '玩家IP地址'");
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
        plugin.getComponentLogger().info(Messages.TableCreateSuccessful.getMessage());

        // 兼容早期版本：ip 字段曾为更短的长度，无法容纳 IPv6 地址
        try {
            manager.executeSQL("ALTER TABLE " + PlayerReward.getTableName() + " MODIFY COLUMN ip VARCHAR(45) COMMENT '玩家IP地址'");
        } catch (Exception e) {
            plugin.getComponentLogger().warn("无法自动更新玩家IP字段长度，请确认 {}.ip 为 VARCHAR(45)", PlayerReward.getTableName(), e);
        }

        plugin.getComponentLogger().info(Messages.DatabaseConnectSuccessful.getMessage());
        return true;
    }

}
