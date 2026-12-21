package io.github.claniel.stresstest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.claniel.stresstest.config.Settings;
import java.time.Duration;
import java.util.ArrayList;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class StartOptionsTest {

    private static Settings settings() {
        return Settings.from(new YamlConfiguration(), new ArrayList<>());
    }

    private static StartOptions ok(int count, String rest) {
        StartOptions.Result r = StartOptions.parse(count, rest, settings());
        assertNull(r.error(), r.error());
        return r.options();
    }

    private static String error(int count, String rest) {
        StartOptions.Result r = StartOptions.parse(count, rest, settings());
        assertNull(r.options());
        assertNotNull(r.error());
        return r.error();
    }

    @Test
    void theCiCommand() {
        StartOptions o = ok(20, "mixed 60s");
        assertEquals(20, o.count());
        assertEquals(Profile.MIXED, o.profile());
        assertEquals(Duration.ofSeconds(60), o.duration());
        assertEquals(Duration.ofSeconds(30), o.ramp());
        assertEquals(Duration.ofSeconds(10), o.baseline());
    }

    @Test
    void wordsInAnyOrder() {
        StartOptions o = ok(5, "2m explore radius=40 world=world_nether center=100,-20 ramp=10s baseline=0");
        assertEquals(Profile.EXPLORE, o.profile());
        assertEquals(Duration.ofMinutes(2), o.duration());
        assertEquals(40, o.effectiveRadius());
        assertEquals("world_nether", o.world());
        assertEquals(100, o.centerX());
        assertEquals(-20, o.centerZ());
        assertEquals(Duration.ofSeconds(10), o.ramp());
        assertEquals(Duration.ZERO, o.baseline());
        assertEquals(Profile.ELYTRA, ok(1, "fly").profile());
        assertTrue(ok(1, "center=spawn").centerAtSpawn());
    }

    @Test
    void defaultsFromTheConfig() {
        StartOptions o = ok(10, "");
        assertEquals(Profile.MIXED, o.profile());
        assertEquals(Duration.ofMinutes(5), o.duration());
        assertEquals(Duration.ofSeconds(30), o.ramp());
    }

    @Test
    void rampIsCutToHalfTheTest() {
        assertEquals(Duration.ofSeconds(10), ok(3, "idle 20s").ramp());
        assertTrue(error(3, "idle 20s ramp=15s").contains("half"));
    }

    @Test
    void limitsAreEnforced() {
        assertTrue(error(101, "idle").contains("limit"));
        assertTrue(error(0, "idle").contains("at least 1"));
        assertTrue(error(5, "31m").contains("longest"));
        assertTrue(error(5, "5s").contains("at least"));
        assertTrue(error(5, "baseline=6m").contains("baseline"));
    }

    @Test
    void unknownInputIsAnError() {
        assertTrue(error(5, "dance").contains("Unknown word"));
        assertTrue(error(5, "idle explore").contains("Unknown word"));
        assertTrue(error(5, "speed=9").contains("Unknown option"));
        assertTrue(error(5, "radius=-3").contains("radius"));
        assertTrue(error(5, "center=1").contains("center"));
        assertTrue(error(5, "world=a;b").contains("world"));
    }

    @Test
    void radiusFollowsSpacing() {
        assertEquals((int) Math.ceil(32 * Math.sqrt(20 / Math.PI)), ok(20, "").effectiveRadius());
        assertEquals(0, ok(20, "spacing=0").effectiveRadius());
    }
}
