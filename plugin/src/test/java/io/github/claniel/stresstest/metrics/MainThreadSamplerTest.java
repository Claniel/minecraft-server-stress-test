package io.github.claniel.stresstest.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MainThreadSamplerTest {

    private static StackTraceElement f(String cls, String method) {
        return new StackTraceElement(cls, method, null, 1);
    }

    private final MainThreadSampler sampler = new MainThreadSampler(Thread.currentThread(), new TickClock(), 10,
            Map.of("com.example.shop.", "Shop", "io.github.claniel.stresstest.", "ServerStressTest"), "ServerStressTest");

    @Test
    void packageOfAPlugin() {
        assertEquals("com.example.shop.", MainThreadSampler.packagePrefix("com.example.shop.bukkit.ShopPlugin"));
        assertEquals("com.example.shop.", MainThreadSampler.packagePrefix("com.example.shop.ShopPlugin"));
        assertEquals("io.github.claniel.stresstest.", MainThreadSampler.packagePrefix("io.github.claniel.stresstest.StressTestPlugin"));
    }

    @Test
    void timeInAPluginCountsForThePlugin() {
        // Index 0 is the innermost frame.
        StackTraceElement[] stack = {
            f("java.util.HashMap", "get"),
            f("com.example.shop.Prices", "lookup"),
            f("org.bukkit.plugin.SimplePluginManager", "callEvent"),
            f("net.minecraft.server.level.ServerPlayer", "doTick"),
            f("net.minecraft.server.MinecraftServer", "tickServer"),
        };
        assertEquals("plugin:Shop", sampler.classify(stack));
    }

    @Test
    void serverWorkIsSplitIntoParts() {
        StackTraceElement[] stack = {
            f("net.minecraft.world.level.pathfinder.PathFinder", "findPath"),
            f("net.minecraft.world.entity.Mob", "aiStep"),
            f("net.minecraft.server.level.ServerLevel", "tickNonPassenger"),
            f("net.minecraft.server.MinecraftServer", "tickServer"),
        };
        assertEquals("mob AI and pathfinding", sampler.classify(stack));
    }

    @Test
    void botLogicIsSeparateFromTheServerWorkItCauses() {
        StackTraceElement[] motor = {
            f("io.github.claniel.stresstest.move.Motor", "step"),
            f("io.github.claniel.stresstest.run.TestRun", "drive"),
            f("org.bukkit.craftbukkit.scheduler.CraftScheduler", "mainThreadHeartbeat"),
            f("net.minecraft.server.MinecraftServer", "tickServer"),
        };
        assertEquals("bot simulation (this plugin)", sampler.classify(motor));
        StackTraceElement[] move = {
            f("net.minecraft.server.network.ServerGamePacketListenerImpl", "handleMovePlayer"),
            f("io.github.claniel.stresstest.nms.v26_3.NmsBridge", "move"),
            f("io.github.claniel.stresstest.run.TestRun", "drive"),
            f("net.minecraft.server.MinecraftServer", "tickServer"),
        };
        assertEquals("players", sampler.classify(move));
    }
}
