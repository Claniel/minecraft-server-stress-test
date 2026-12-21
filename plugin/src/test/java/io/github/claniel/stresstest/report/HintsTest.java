package io.github.claniel.stresstest.report;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HintsTest {

    private static boolean has(List<Hints.Hint> hints, String id) {
        return hints.stream().anyMatch(h -> h.id().equals(id));
    }

    @Test
    void hintsFollowTheNumbers() {
        Analysis a = Analysis.of(Samples.rising(0.5));
        List<Hints.Hint> hints = Hints.of(a, new Hints.Facts(16, 12, false),
                Map.of("SlowPlugin", 200, "TinyPlugin", 10), Map.of("entities", 300), 1000);
        assertTrue(has(hints, "lag"));
        assertTrue(has(hints, "view-distance"));
        assertTrue(has(hints, "simulation-distance"));
        assertTrue(has(hints, "entity-ticking"));
        assertTrue(hints.stream().anyMatch(h -> h.title().contains("SlowPlugin")));
        assertFalse(hints.stream().anyMatch(h -> h.title().contains("TinyPlugin")));
        assertTrue(has(hints, "profile"));
    }

    @Test
    void aHealthyServerGetsNoWarnings() {
        Analysis a = Analysis.of(Samples.rising(0.05));
        List<Hints.Hint> hints = Hints.of(a, new Hints.Facts(8, 6, true), Map.of(), Map.of("players", 50), 1000);
        assertTrue(has(hints, "headroom"));
        assertFalse(has(hints, "lag"));
        assertFalse(has(hints, "view-distance"));
        assertFalse(has(hints, "pregenerate"));
    }
}
