package top.mcnova.novaOnline.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DurationsTest {
    @Test
    void validUnitsAndExplicitZero() {
        assertEquals(0L, Durations.parseSeconds("0"));
        assertEquals(3600L, Durations.parseSeconds(" 1 H "));
        assertEquals(600L, Durations.parseSeconds("10m"));
    }

    @Test
    void malformedOrOverflowingDurationsNeverUnlockRewards() {
        for (String input : new String[]{"", "-1", "oops", "1hr", "999999999999999999999", Long.MAX_VALUE + "d"}) {
            assertThrows(IllegalArgumentException.class, () -> Durations.parseSeconds(input));
        }
    }
}
