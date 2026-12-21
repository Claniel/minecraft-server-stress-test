package io.github.claniel.stresstest;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Bot names and ids. Every bot name starts with {@code Bot_}, which cannot be
 * changed in the config, so nobody mistakes a bot for a person. In the tab
 * list the bots are also shown as {@code [Bot] Test01}.
 */
public final class BotNames {

    public static final String PREFIX = "Bot_";
    public static final String TAB_PREFIX = "[Bot] ";

    private static final Pattern BASE = Pattern.compile("[A-Za-z0-9]{1,8}");
    private static final Pattern MINECRAFT_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private BotNames() {
    }

    /** The part of the name a server owner may choose: 1 to 8 letters or digits. */
    public static boolean validBase(String base) {
        return base != null && BASE.matcher(base).matches();
    }

    /** For example Bot_Test01 for the first of 20 bots. Always a valid Minecraft name. */
    public static String name(String base, int number, int total) {
        if (!validBase(base)) {
            throw new IllegalArgumentException("invalid name base: " + base);
        }
        if (number < 1 || number > Math.max(total, 1) || total > 999) {
            throw new IllegalArgumentException("bot number out of range: " + number + " of " + total);
        }
        int digits = Math.max(2, String.valueOf(total).length());
        String name = PREFIX + base + String.format("%0" + digits + "d", number);
        if (!validMinecraftName(name)) {
            throw new IllegalStateException("not a valid player name: " + name);
        }
        return name;
    }

    public static boolean validMinecraftName(String name) {
        return name != null && MINECRAFT_NAME.matcher(name).matches();
    }

    /** True for any name in the bot format, from this run or an old one. */
    public static boolean looksLikeBot(String name) {
        return name != null && name.startsWith(PREFIX);
    }

    /**
     * A name based id in a namespace of its own. It never matches an online
     * (Mojang) id, nor the offline id of a real player with the same name, and it
     * changes with every test run, so no old data is ever loaded for a bot.
     */
    public static UUID uuid(String runId, String name) {
        return UUID.nameUUIDFromBytes(("ServerStressTest:" + runId + ":" + name).getBytes(StandardCharsets.UTF_8));
    }

    /** The name shown in the tab list. */
    public static String tabName(String name) {
        return TAB_PREFIX + name.substring(PREFIX.length());
    }
}
