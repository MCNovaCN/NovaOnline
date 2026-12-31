package top.mcnova.novaOnline.storage.file;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import top.mcnova.novaOnline.storage.Messages;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MessagesFileTest {
    @TempDir Path dir;

    @Test
    void firstLoadWritesDefaultsAndReloadUsesTheNewPrefix() throws IOException {
        Path file = Files.createFile(dir.resolve("messages.yml"));
        MessagesFile messages = new MessagesFile(file.toFile());
        messages.load();
        assertTrue(Files.readString(file).contains("reward_claim_reminder"));
        Files.writeString(file, "prefix: 'NEW'\n");
        messages.load();
        assertTrue(Messages.RewardClaimReminder.getRawMessage().startsWith("NEW "));
        assertTrue(Files.readString(file).contains("%prefix%"));
    }

    @Test
    void invalidYamlIsNeverOverwritten() throws IOException {
        Path file = Files.writeString(dir.resolve("messages.yml"), "prefix: [");
        assertThrows(IllegalStateException.class, () -> new MessagesFile(file.toFile()).load());
        assertEquals("prefix: [", Files.readString(file));
    }
}
