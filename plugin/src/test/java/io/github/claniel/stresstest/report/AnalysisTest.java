package io.github.claniel.stresstest.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class AnalysisTest {

    @Test
    void findsTheBotCountWhereTheServerFellBehind() {
        Analysis a = Analysis.of(Samples.rising(0.5));
        assertEquals(5.0, a.baselineMspt());
        assertEquals(20.0, a.baselineTps());
        assertEquals(100, a.peakBots());
        // 5 + 0.5 * bots > 50 first at 100 bots (55 ms); 90 bots is exactly 50.
        assertEquals(100, a.lagAtBots());
        assertEquals(60.0, a.lagAtSeconds());
        assertNull(a.estimateBots());
        assertTrue(a.headline().contains("100 bots"));
    }

    @Test
    void estimatesWhenTheLimitWasNotReached() {
        Analysis a = Analysis.of(Samples.rising(0.2));
        assertNull(a.lagAtBots());
        assertNotNull(a.estimateBots());
        // 5 + 0.2 * bots = 50 at 225 bots.
        assertEquals(225, a.estimateBots(), 1);
        assertEquals(1.0, a.estimateR2());
        assertTrue(a.headline().contains("estimate"));
    }

    @Test
    void noEstimateFromAFlatLine() {
        Analysis a = Analysis.of(Samples.rising(0.0));
        assertNull(a.lagAtBots());
        assertNull(a.estimateBots());
    }

    @Test
    void spikesAreReportedSeparately() {
        Analysis a = Analysis.of(Samples.rising(0.35));
        // p95 is 1.5 x mean in the made up samples: 1.5 * (5 + 0.35 * bots) > 50 first at 90 bots.
        assertEquals(90, a.spikesAtBots());
        assertNull(a.lagAtBots());
    }

    @Test
    void emptyTest() {
        Analysis a = Analysis.of(List.of());
        assertEquals(0, a.peakBots());
        assertTrue(a.headline().startsWith("No bots"));
    }
}
