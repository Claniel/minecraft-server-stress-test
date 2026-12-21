package io.github.claniel.stresstest.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class DurationsTest {

    @Test
    void parsesShortForms() {
        assertEquals(Duration.ofSeconds(60), Durations.parse("60s"));
        assertEquals(Duration.ofSeconds(60), Durations.parse("60"));
        assertEquals(Duration.ofMinutes(5), Durations.parse("5m"));
        assertEquals(Duration.ofMinutes(90), Durations.parse("1h30m"));
        assertEquals(Duration.ofSeconds(3725), Durations.parse(" 1H2M5S "));
    }

    @Test
    void rejectsOtherText() {
        assertNull(Durations.parse(null));
        assertNull(Durations.parse(""));
        assertNull(Durations.parse("5x"));
        assertNull(Durations.parse("-1"));
        assertNull(Durations.parse("1.5m"));
        assertNull(Durations.parse("mixed"));
    }

    @Test
    void formatsBack() {
        assertEquals("0s", Durations.format(Duration.ZERO));
        assertEquals("45s", Durations.format(Duration.ofSeconds(45)));
        assertEquals("1m", Durations.format(Duration.ofSeconds(60)));
        assertEquals("1h2m3s", Durations.format(Duration.ofSeconds(3723)));
        for (String s : new String[] {"10s", "5m", "1h30m", "2h"}) {
            assertEquals(s, Durations.format(Durations.parse(s)));
        }
    }
}
