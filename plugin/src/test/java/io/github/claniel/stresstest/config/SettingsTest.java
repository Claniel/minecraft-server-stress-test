package io.github.claniel.stresstest.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.claniel.stresstest.Profile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class SettingsTest {

    private static YamlConfiguration bundled() throws Exception {
        try (var in = SettingsTest.class.getResourceAsStream("/config.yml")) {
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void bundledConfigHasNoWarnings() throws Exception {
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.from(bundled(), warnings);
        assertEquals(List.of(), warnings);
        assertEquals(100, s.maxBots());
        assertEquals(Duration.ofMinutes(30), s.maxDuration());
        assertEquals(Profile.MIXED, s.defaultProfile());
        assertEquals("Test", s.nameBase());
        assertEquals(Settings.SERVER_VIEW_DISTANCE, s.viewDistance());
        assertEquals(Settings.defaultWeights(), s.mixWeights());
        assertTrue(s.commands().contains("help"));
        assertEquals("https://claniel.github.io/minecraft-server-optimization/", s.guideUrl());
    }

    @Test
    void emptyConfigUsesDefaults() {
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.from(new YamlConfiguration(), warnings);
        assertEquals(List.of(), warnings);
        assertEquals(100, s.maxBots());
        assertFalse(s.chatMessages().isEmpty());
    }

    @Test
    void hardLimitsCannotBeRaised() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("limits.max-bots", 100000);
        c.set("limits.max-duration", "48h");
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.from(c, warnings);
        assertEquals(Settings.BOTS_CEILING, s.maxBots());
        assertEquals(Settings.DURATION_CEILING, s.maxDuration());
        assertEquals(2, warnings.size());
    }

    @Test
    void nameBaseMustStayInTheMarkedFormat() {
        for (String bad : new String[] {"Real_Player", "Notch Fan", "ABCDEFGHI", "", "x-y"}) {
            YamlConfiguration c = new YamlConfiguration();
            c.set("bots.name-base", bad);
            List<String> warnings = new ArrayList<>();
            assertEquals("Test", Settings.from(c, warnings).nameBase(), bad);
            assertEquals(1, warnings.size(), bad);
        }
    }

    @Test
    void reportFolderCannotLeaveThePluginFolder() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("reports.folder", "../../world");
        List<String> warnings = new ArrayList<>();
        assertEquals("reports", Settings.from(c, warnings).reportFolder());
        assertEquals(1, warnings.size());
    }

    @Test
    void badWeightsFallBackToTheDefaultMix() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("profiles.mixed.weights.explore", 0);
        c.set("profiles.mixed.weights.nothing", 5);
        List<String> warnings = new ArrayList<>();
        assertEquals(Settings.defaultWeights(), Settings.from(c, warnings).mixWeights());
        assertEquals(1, warnings.size());
    }
}
