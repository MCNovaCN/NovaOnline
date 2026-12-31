package top.mcnova.novaOnline.listener;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class NewYearCountdownTest {
    @Test
    void neverCelebratesBeforeMidnightAndHandlesLateTicks() {
        LocalDateTime target = LocalDateTime.of(2027, 1, 1, 0, 0);
        assertEquals(Duration.ofSeconds(1), NewYearCountdown.remainingUntil(target.minusNanos(1), target));
        assertEquals(Duration.ZERO, NewYearCountdown.remainingUntil(target, target));
        assertEquals(Duration.ZERO, NewYearCountdown.remainingUntil(target.plusSeconds(2), target));
    }

    @Test
    void showsWholeDaysAsWellAsHours() {
        String message = NewYearCountdown.describe("player", 2027, Duration.ofHours(49));
        assertTrue(message.contains("2 <aqua>天"));
        assertTrue(message.contains("1 <aqua>小时"));
    }
}
