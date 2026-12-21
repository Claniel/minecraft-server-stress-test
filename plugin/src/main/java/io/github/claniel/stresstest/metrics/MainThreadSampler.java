package io.github.claniel.stresstest.metrics;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.bukkit.plugin.Plugin;

/**
 * Looks at the main thread's stack many times a second while a tick runs, and
 * counts where the time goes: which plugin, or which part of the server. It is
 * an estimate from samples, like a simple profiler. For a full flame graph use
 * spark.
 */
public final class MainThreadSampler {

    /** Stack markers for server work, checked from the outermost frame inwards. The deepest match wins. */
    static final String[][] MARKERS = {
        {"net.minecraft.server.network.ServerConnectionListener", "network"},
        {"net.minecraft.server.level.ServerLevel.tickChunk", "chunk ticks and mob spawning"},
        {"net.minecraft.world.level.NaturalSpawner", "chunk ticks and mob spawning"},
        {"net.minecraft.server.level.ServerChunkCache.tick", "chunk ticks and mob spawning"},
        {"ca.spottedleaf.moonrise", "chunk system"},
        {"net.minecraft.server.level.ChunkMap", "chunk system"},
        {"net.minecraft.server.level.DistanceManager", "chunk system"},
        {"net.minecraft.server.level.ServerEntity", "entity tracking"},
        {"net.minecraft.server.level.ChunkMap$TrackedEntity", "entity tracking"},
        {"net.minecraft.world.level.ticks.LevelTicks", "block and fluid ticks"},
        {"net.minecraft.world.level.redstone", "redstone"},
        {"net.minecraft.world.level.block.RedStoneWireBlock", "redstone"},
        {"net.minecraft.world.level.block.piston", "redstone"},
        {"net.minecraft.world.level.Level.tickBlockEntities", "block entities"},
        {"net.minecraft.world.level.block.entity", "block entities"},
        {"net.minecraft.server.level.ServerLevel.tickNonPassenger", "entities"},
        {"net.minecraft.server.level.ServerLevel.tickPassenger", "entities"},
        {"net.minecraft.world.entity.ai", "mob AI and pathfinding"},
        {"net.minecraft.world.level.pathfinder", "mob AI and pathfinding"},
        {"net.minecraft.server.level.ServerPlayer", "players"},
        {"net.minecraft.server.network.ServerGamePacketListenerImpl", "players"},
        {"net.minecraft.server.network.ServerCommonPacketListenerImpl", "players"},
        {"net.minecraft.server.network.PlayerChunkSender", "players"},
        {"net.minecraft.world.level.lighting", "lighting"},
        {"ca.spottedleaf.starlight", "lighting"},
        {"net.minecraft.world.level.chunk.storage", "saving"},
        {"net.minecraft.server.MinecraftServer.saveEverything", "saving"},
        {"net.minecraft.server.MinecraftServer.saveAllChunks", "saving"},
        {"net.minecraft.world.level.levelgen", "world generation"},
    };

    private static final List<String> NOT_PLUGINS = List.of("java.", "javax.", "jdk.", "sun.", "com.sun.",
            "net.minecraft.", "org.bukkit.", "io.papermc.", "com.destroystokyo.", "org.spigotmc.", "ca.spottedleaf.",
            "com.mojang.", "io.netty.", "it.unimi.", "com.google.", "net.kyori.", "org.slf4j.", "org.apache.",
            "co.aikar.", "net.md_5.", "org.jline.", "org.purpurmc.", "me.lucko.spark.");

    private final Thread main;
    private final TickClock clock;
    private final long intervalNanos;
    private final Map<String, String> prefixes = new LinkedHashMap<>();
    private final String self;
    private final Map<String, String> classCache = new HashMap<>();
    private final Map<String, Integer> plugins = new HashMap<>();
    private final Map<String, Integer> parts = new HashMap<>();
    private volatile boolean running;
    private Thread thread;
    private int samples;

    public MainThreadSampler(Thread main, TickClock clock, int intervalMs, Plugin[] installed, Plugin self) {
        this(main, clock, intervalMs, prefixesOf(installed), self.getName());
    }

    MainThreadSampler(Thread main, TickClock clock, int intervalMs, Map<String, String> prefixes, String self) {
        this.main = main;
        this.clock = clock;
        this.intervalNanos = TimeUnit.MILLISECONDS.toNanos(intervalMs);
        this.self = self;
        this.prefixes.putAll(prefixes);
    }

    private static Map<String, String> prefixesOf(Plugin[] installed) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Plugin p : installed) {
            out.put(packagePrefix(p.getClass().getName()), p.getName());
        }
        return out;
    }

    /** The package a plugin's code lives in, from its main class: com.example.myplugin.bukkit.Main -> com.example.myplugin */
    static String packagePrefix(String mainClass) {
        int dot = mainClass.lastIndexOf('.');
        String pkg = dot < 0 ? "" : mainClass.substring(0, dot);
        for (String tail : new String[] {".bukkit", ".paper", ".spigot", ".plugin", ".platform", ".loader", ".bootstrap", ".main"}) {
            if (pkg.endsWith(tail) && pkg.indexOf('.') != pkg.lastIndexOf('.')) {
                pkg = pkg.substring(0, pkg.length() - tail.length());
            }
        }
        return pkg + ".";
    }

    public void start() {
        running = true;
        thread = new Thread(this::run, "ServerStressTest sampler");
        thread.setDaemon(true);
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void run() {
        long next = System.nanoTime();
        while (running) {
            next += intervalNanos;
            if (clock.inTick()) {
                StackTraceElement[] stack = main.getStackTrace();
                if (clock.inTick() && stack.length > 0) {
                    record(stack);
                }
            }
            long sleep = next - System.nanoTime();
            if (sleep > 0) {
                try {
                    TimeUnit.NANOSECONDS.sleep(sleep);
                } catch (InterruptedException e) {
                    return;
                }
            } else {
                next = System.nanoTime();
            }
        }
    }

    private synchronized void record(StackTraceElement[] stack) {
        samples++;
        String where = classify(stack);
        if (where.startsWith("plugin:")) {
            plugins.merge(where.substring(7), 1, Integer::sum);
        } else {
            parts.merge(where, 1, Integer::sum);
        }
    }

    /** "plugin:Name" or a part of the server. Index 0 of the stack is the innermost frame. */
    String classify(StackTraceElement[] stack) {
        boolean ours = false;
        for (StackTraceElement frame : stack) {
            String plugin = pluginOf(frame.getClassName());
            if (plugin == null) {
                continue;
            }
            if (plugin.equals(self)) {
                ours = true;
                break;
            }
            return "plugin:" + plugin;
        }
        String part = null;
        for (int i = stack.length - 1; i >= 0; i--) {
            String pluginHere = pluginOf(stack[i].getClassName());
            if (pluginHere != null && pluginHere.equals(self)) {
                // Inside the bot loop: only server work it triggers counts as server work.
                part = null;
                continue;
            }
            String full = stack[i].getClassName() + "." + stack[i].getMethodName();
            for (String[] m : MARKERS) {
                if (full.startsWith(m[0])) {
                    part = m[1];
                    break;
                }
            }
        }
        if (part != null) {
            return part;
        }
        return ours ? "bot simulation (this plugin)" : "other server work";
    }

    private String pluginOf(String className) {
        String cached = classCache.get(className);
        if (cached != null) {
            return cached.isEmpty() ? null : cached;
        }
        String found = "";
        boolean server = false;
        for (String p : NOT_PLUGINS) {
            if (className.startsWith(p)) {
                server = true;
                break;
            }
        }
        if (!server) {
            int best = -1;
            for (Map.Entry<String, String> e : prefixes.entrySet()) {
                if (className.startsWith(e.getKey()) && e.getKey().length() > best) {
                    best = e.getKey().length();
                    found = e.getValue();
                }
            }
        }
        if (classCache.size() < 100_000) {
            classCache.put(className, found);
        }
        return found.isEmpty() ? null : found;
    }

    public synchronized int samples() {
        return samples;
    }

    public synchronized Map<String, Integer> plugins() {
        return new HashMap<>(plugins);
    }

    public synchronized Map<String, Integer> parts() {
        return new HashMap<>(parts);
    }
}
