package io.github.claniel.stresstest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class PlatformTest {

    @Test
    void readsTheMinecraftVersion() {
        assertEquals("1.21.11", Platform.versionFrom("1.21.11-R0.1-SNAPSHOT"));
        assertEquals("26.3", Platform.versionFrom("26.3.build.277-stable"));
        assertEquals("26.4.1", Platform.versionFrom("26.4.1-R0.1-SNAPSHOT"));
        assertNull(Platform.versionFrom("unknown"));
        assertNull(Platform.versionFrom(null));
    }

    @Test
    void picksTheBridge() {
        assertEquals("v1_21_11", Platform.bridgeFor("1.21.11"));
        assertEquals("v26_3", Platform.bridgeFor("26.3"));
        assertEquals("v26_3", Platform.bridgeFor("26.4.1"));
        assertNull(Platform.bridgeFor("1.21.10"));
        assertNull(Platform.bridgeFor("1.20.6"));
        assertNull(Platform.bridgeFor(null));
    }

    @Test
    void testedVersionsHaveNoWarning() {
        // The test classpath has the Paper API, so the Paper check passes.
        for (String v : Platform.SUPPORTED) {
            Platform.Check c = Platform.check(v);
            assertEquals(true, c.ok(), v);
            assertEquals(0, c.message().size(), v);
        }
        Platform.Check newer = Platform.check("26.4.1");
        assertEquals(true, newer.ok());
        assertEquals(1, newer.message().size());
        assertEquals(false, Platform.check("1.20.4").ok());
    }
}
