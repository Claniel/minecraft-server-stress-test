package io.github.claniel.stresstest.move;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MotorTest {

    /** Flat ground at y=64 (blocks below 64 are solid), a wall at z >= 20, chunks loaded up to x=31. */
    static final class TestWorld implements Motor.World {
        boolean wall;

        @Override
        public boolean free(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
            if (minY < 64) {
                return false;
            }
            return !(wall && maxZ > 20 && minY < 66);
        }

        @Override
        public boolean loaded(int chunkX, int chunkZ) {
            return chunkX <= 1;
        }
    }

    @Test
    void fallsAndLands() {
        Motor m = new Motor();
        m.reset(0.5, 70, 0.5);
        TestWorld w = new TestWorld();
        for (int i = 0; i < 60; i++) {
            m.walk(w, 0, 0, 0, false, false, false);
        }
        assertTrue(m.onGround);
        assertEquals(64, m.y, 0.05);
    }

    @Test
    void walksAtPlayerSpeed() {
        Motor m = new Motor();
        m.reset(0.5, 64, 0.5);
        m.onGround = true;
        TestWorld w = new TestWorld();
        for (int i = 0; i < 20; i++) {
            m.walk(w, 0, 1, 0, false, false, false);
        }
        double walked = m.z - 0.5;
        // A walking player moves about 4.3 blocks per second.
        assertTrue(walked > 3.5 && walked < 4.8, "walked " + walked);
        assertEquals(0.5, m.x, 1e-6);

        Motor s = new Motor();
        s.reset(0.5, 64, -10);
        s.onGround = true;
        for (int i = 0; i < 20; i++) {
            s.walk(w, 0, 1, 0, false, true, false);
        }
        assertTrue(s.z + 10 > walked, "sprint is faster");
    }

    @Test
    void yawNinetyIsWest() {
        Motor m = new Motor();
        m.reset(10, 64, 0.5);
        m.onGround = true;
        TestWorld w = new TestWorld();
        for (int i = 0; i < 10; i++) {
            m.walk(w, 90, 1, 0, false, false, false);
        }
        assertTrue(m.x < 10);
    }

    @Test
    void stopsAtAWallAndCanJump() {
        Motor m = new Motor();
        m.reset(0.5, 64, 15);
        m.onGround = true;
        TestWorld w = new TestWorld();
        w.wall = true;
        for (int i = 0; i < 40; i++) {
            m.walk(w, 0, 1, 0, false, false, false);
        }
        assertTrue(m.z <= 19.7 + 1e-6, "z " + m.z);
        assertTrue(m.horizontalCollision);
        m.walk(w, 0, 0, 0, true, false, false);
        assertTrue(m.y > 64);
    }

    @Test
    void waitsAtUnloadedChunks() {
        Motor m = new Motor();
        m.reset(31.5, 64, 0.5);
        m.onGround = true;
        TestWorld w = new TestWorld();
        for (int i = 0; i < 40; i++) {
            m.walk(w, -90, 1, 0, false, true, false);
        }
        assertTrue(m.x < 32, "x " + m.x);
        assertTrue(m.waitingForChunk);
    }

    @Test
    void fliesAtTheGivenSpeed() {
        Motor m = new Motor();
        m.reset(0.5, 100, 0.5);
        TestWorld w = new TestWorld();
        for (int i = 0; i < 20; i++) {
            m.fly(w, 0, 0, 1.5);
        }
        assertEquals(30.5, m.z, 1e-6);
        assertEquals(100, m.y, 1e-6);
        assertFalse(m.onGround);
        m.fly(w, 0, -90, 1);
        assertEquals(101, m.y, 1e-6);
    }

    @Test
    void knockbackReplacesVelocity() {
        Motor m = new Motor();
        m.reset(0.5, 64, 0.5);
        m.onGround = true;
        m.push(0.4, 0.36, 0);
        m.walk(new TestWorld(), 0, 0, 0, false, false, false);
        assertTrue(m.x > 0.8);
        assertTrue(m.y > 64);
    }
}
