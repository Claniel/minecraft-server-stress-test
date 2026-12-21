package io.github.claniel.stresstest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BotNamesTest {

    @Test
    void namesAreMarkedAndValid() {
        assertEquals("Bot_Test01", BotNames.name("Test", 1, 20));
        assertEquals("Bot_Test020", BotNames.name("Test", 20, 100));
        assertEquals("Bot_ABCDEFGH999", BotNames.name("ABCDEFGH", 999, 999));
        for (int total : new int[] {1, 9, 10, 99, 100, 500, 999}) {
            for (int i = 1; i <= total; i += Math.max(1, total / 7)) {
                String name = BotNames.name("ABCDEFGH", i, total);
                assertTrue(BotNames.validMinecraftName(name), name);
                assertTrue(BotNames.looksLikeBot(name), name);
            }
        }
    }

    @Test
    void onlyTheBaseCanChange() {
        assertTrue(BotNames.validBase("Load1"));
        assertFalse(BotNames.validBase("Real_Name"));
        assertFalse(BotNames.validBase("ABCDEFGHI"));
        assertFalse(BotNames.validBase(""));
        assertFalse(BotNames.validBase(null));
        assertThrows(IllegalArgumentException.class, () -> BotNames.name("Bad Name", 1, 1));
        assertThrows(IllegalArgumentException.class, () -> BotNames.name("Test", 0, 5));
        assertThrows(IllegalArgumentException.class, () -> BotNames.name("Test", 1, 1000));
    }

    @Test
    void tabNameShowsBot() {
        assertEquals("[Bot] Test01", BotNames.tabName("Bot_Test01"));
    }

    @Test
    void idsAreNewForEveryRunAndNeverAPlayerId() {
        UUID a = BotNames.uuid("run-a", "Bot_Test01");
        UUID b = BotNames.uuid("run-b", "Bot_Test01");
        assertNotEquals(a, b);
        assertEquals(a, BotNames.uuid("run-a", "Bot_Test01"));
        UUID offline = UUID.nameUUIDFromBytes("OfflinePlayer:Bot_Test01".getBytes(StandardCharsets.UTF_8));
        assertNotEquals(offline, a);
        // Online (Mojang) ids are version 4, these are version 3.
        assertEquals(3, a.version());
        Set<UUID> seen = new HashSet<>();
        for (int i = 1; i <= 500; i++) {
            assertTrue(seen.add(BotNames.uuid("run", BotNames.name("Test", i, 500))));
        }
    }
}
