package top.mcnova.novaOnline.storage;

import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

class DataTablesTest {
    @Test
    void upgradingOldTablesTwicePreservesRowsAndAcceptsIpv6() throws SQLException {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:upgrade;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
             var sql = connection.createStatement()) {
            sql.execute("CREATE TABLE old_sessions (id INT PRIMARY KEY, quit_time DATETIME)");
            sql.execute("CREATE TABLE old_rewards (ip VARCHAR(15))");
            sql.execute("INSERT INTO old_sessions VALUES (42, NULL)");
            sql.execute("INSERT INTO old_rewards VALUES ('203.0.113.1')");
            DataTables.migrate(connection, "old_sessions", "old_rewards");
            DataTables.migrate(connection, "old_sessions", "old_rewards");
            sql.execute("INSERT INTO old_rewards (ip) VALUES ('2001:db8:1234:5678:90ab:cdef:1234:5678')");
            try (var rows = sql.executeQuery("SELECT last_seen FROM old_sessions WHERE id = 42")) {
                assertTrue(rows.next());
                assertNull(rows.getTimestamp(1));
            }
            try (var rows = sql.executeQuery("SELECT * FROM old_rewards WHERE ip = '203.0.113.1'")) {
                assertTrue(rows.next());
                assertNull(rows.getString("delivery_state"));
            }
        }
    }

    @Test
    void failedTransactionDoesNotKeepPartialWrites() throws SQLException {
        DatabaseManager db = TestDatabase.create();
        try {
            assertThrows(CompletionException.class, () -> db.transaction(connection -> {
                DatabaseManager.update(connection, "INSERT INTO test_reward_lock VALUES (?)", "daily");
                throw new SQLException("simulate failed claim");
            }).join());
            assertEquals(1, db.update("INSERT INTO test_reward_lock VALUES (?)", "daily").join());
        } finally {
            db.close();
        }
    }
}
