package top.mcnova.novaOnline.storage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(20)
class DatabaseLoadTest {
    private DatabaseManager db;
    private final CountDownLatch release = new CountDownLatch(1);

    @BeforeEach
    void open() throws SQLException {
        db = TestDatabase.create();
    }

    @AfterEach
    void close() {
        release.countDown();
        db.close();
    }

    @Test
    void claimQueueRejectsExcessWithoutBlockingQuitWrites() throws Exception {
        var entered = new CountDownLatch(2);
        var transactions = new ArrayList<CompletableFuture<Integer>>();
        try {
            for (int i = 0; i < 2; i++) {
                transactions.add(db.transaction(connection -> {
                    entered.countDown();
                    try {
                        if (!release.await(10, TimeUnit.SECONDS)) throw new SQLException("timeout");
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new SQLException(ex);
                    }
                    return 1;
                }));
            }
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            int rejected = 0;
            for (int i = 0; i < 500; i++) {
                var tx = db.transaction(connection -> 1);
                if (tx.isCompletedExceptionally()) rejected++;
                else transactions.add(tx);
            }
            assertEquals(436, rejected);
            assertEquals(1, db.update("INSERT INTO test_player_data (uuid) VALUES (?)", "quit")
                    .get(2, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            CompletableFuture.allOf(transactions.toArray(CompletableFuture[]::new)).join();
        }
    }

    @Test
    void saturatedReadsDoNotDelaySessionWrites() throws Exception {
        var entered = new CountDownLatch(4);
        var reads = new ArrayList<CompletableFuture<Integer>>();
        for (int i = 0; i < 4; i++) {
            reads.add(db.query("SELECT 1", rows -> {
                entered.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new SQLException("timeout");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new SQLException(ex);
                }
                return 1;
            }));
        }
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertEquals(1, db.update("INSERT INTO test_player_data (uuid) VALUES (?)", "session")
                    .get(2, TimeUnit.SECONDS));
            int rejected = 0;
            for (int i = 0; i < 500; i++) {
                var read = db.query("SELECT 1", rows -> 1);
                if (read.isCompletedExceptionally()) rejected++;
                else reads.add(read);
            }
            assertEquals(372, rejected);
        } finally {
            release.countDown();
            CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new)).join();
        }
    }
}
