package io.github.claniel.stresstest;

import java.util.List;

/** Decides whether this server can run the plugin, and which bridge to use. */
public final class Platform {

    /** Versions that are built for and tested in CI. */
    public static final List<String> SUPPORTED = List.of("1.21.11", "26.3");

    private static final String BRIDGE = "io.github.claniel.stresstest.nms.%s.NmsBridge";

    private Platform() {
    }

    /**
     * @param ok          the plugin can start
     * @param bridgeClass the bridge implementation for this version
     * @param message     why it cannot start, or a warning when it can
     */
    public record Check(boolean ok, String bridgeClass, List<String> message) {
    }

    static Check check(String minecraftVersion) {
        if (classExists("io.papermc.paper.threadedregions.RegionizedServer")) {
            return new Check(false, null, List.of(
                    "ServerStressTest does not run on Folia, so it turned itself off.",
                    "Folia ticks each region on its own thread. The bots, the tick timing and the report",
                    "all assume one main thread, so the numbers would be wrong. Run the test on Paper",
                    "with a copy of your world instead."));
        }
        if (!classExists("com.destroystokyo.paper.event.server.ServerTickEndEvent")
                || !classExists("io.papermc.paper.event.player.AsyncChatEvent")) {
            return new Check(false, null, List.of(
                    "ServerStressTest needs Paper or a Paper fork such as Purpur, so it turned itself off.",
                    "It creates the bots with Paper's server internals (Mojang names) and measures",
                    "ticks with Paper events. Spigot and CraftBukkit have neither."));
        }
        String module = bridgeFor(minecraftVersion);
        if (module == null) {
            return new Check(false, null, List.of(
                    "ServerStressTest does not support Minecraft " + minecraftVersion + ", so it turned itself off.",
                    "Supported versions: " + String.join(", ", SUPPORTED) + "."));
        }
        List<String> warning = SUPPORTED.contains(minecraftVersion) ? List.of()
                : List.of("Minecraft " + minecraftVersion + " is not tested. Using the " + versionOf(module) + " bridge.");
        return new Check(true, BRIDGE.formatted(module), warning);
    }

    /** The Minecraft version from the Bukkit version: 1.21.11-R0.1-SNAPSHOT and 26.3.build.277-stable both work. */
    static String versionFrom(String bukkitVersion) {
        if (bukkitVersion == null) {
            return null;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\d+(\\.\\d+)*").matcher(bukkitVersion.trim());
        return m.find() ? m.group() : null;
    }

    /** The bridge package for a Minecraft version, or null if there is none. */
    static String bridgeFor(String version) {
        if (version == null) {
            return null;
        }
        if (version.equals("1.21.11")) {
            return "v1_21_11";
        }
        String[] parts = version.split("\\.");
        if (parts.length >= 2 && parts[0].equals("26")) {
            // 26.x releases are close to each other, the newest bridge is tried for all of them.
            return "v26_3";
        }
        return null;
    }

    private static String versionOf(String module) {
        return module.substring(1).replace('_', '.');
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, Platform.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
