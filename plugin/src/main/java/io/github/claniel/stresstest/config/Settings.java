package io.github.claniel.stresstest.config;

import io.github.claniel.stresstest.BotNames;
import io.github.claniel.stresstest.Profile;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Everything from config.yml, checked and clamped. The hard limits in this
 * class win over the file: a config cannot raise them.
 */
public record Settings(
        int maxBots,
        Duration maxDuration,
        Profile defaultProfile,
        Duration defaultDuration,
        Duration baseline,
        Duration ramp,
        Duration sampleEvery,
        String nameBase,
        int viewDistance,
        boolean loginEvents,
        boolean quietMessages,
        boolean chatVisibleToPlayers,
        int spacing,
        int exploreMaxDistance,
        double sprintChance,
        double elytraSpeed,
        int elytraAltitude,
        boolean spawnMobs,
        int maxMobsPerBot,
        int farmSearchRadius,
        Duration chatEvery,
        Duration commandEvery,
        List<String> chatMessages,
        List<String> commands,
        Map<Profile, Integer> mixWeights,
        boolean samplerEnabled,
        int samplerIntervalMs,
        boolean restoreBlocks,
        boolean removeMobs,
        boolean removeDrops,
        boolean removePluginFiles,
        String reportFolder,
        String guideUrl) {

    /** No config can go above these. */
    public static final int BOTS_CEILING = 500;
    public static final Duration DURATION_CEILING = Duration.ofHours(2);
    /** 0 in view-distance means "use the server's view distance". */
    public static final int SERVER_VIEW_DISTANCE = 0;

    public static final String GUIDE_URL = "https://claniel.github.io/minecraft-server-optimization/";

    public static Settings from(ConfigurationSection c, List<String> warnings) {
        int maxBots = clamp(c.getInt("limits.max-bots", 100), 1, BOTS_CEILING, "limits.max-bots", warnings);
        Duration maxDuration = duration(c, "limits.max-duration", "30m", warnings);
        if (maxDuration.compareTo(DURATION_CEILING) > 0) {
            warnings.add("limits.max-duration is above the hard limit, using " + Durations.format(DURATION_CEILING));
            maxDuration = DURATION_CEILING;
        }
        if (maxDuration.isZero()) {
            maxDuration = Duration.ofMinutes(1);
        }
        Profile profile = Profile.byName(c.getString("test.default-profile", "mixed"));
        if (profile == null) {
            warnings.add("test.default-profile is not a profile, using mixed");
            profile = Profile.MIXED;
        }
        Duration defaultDuration = min(duration(c, "test.default-duration", "5m", warnings), maxDuration);

        String base = c.getString("bots.name-base", "Test");
        if (!BotNames.validBase(base)) {
            warnings.add("bots.name-base must be 1 to 8 letters or digits, using Test");
            base = "Test";
        }
        String vd = c.getString("bots.view-distance", "server");
        int viewDistance = SERVER_VIEW_DISTANCE;
        if (!"server".equalsIgnoreCase(vd)) {
            try {
                viewDistance = clamp(Integer.parseInt(vd.trim()), 2, 32, "bots.view-distance", warnings);
            } catch (NumberFormatException e) {
                warnings.add("bots.view-distance must be a number or server");
            }
        }

        Map<Profile, Integer> weights = new EnumMap<>(Profile.class);
        ConfigurationSection w = c.getConfigurationSection("profiles.mixed.weights");
        if (w != null) {
            for (String key : w.getKeys(false)) {
                Profile p = Profile.byName(key);
                if (p == null || p == Profile.MIXED) {
                    warnings.add("profiles.mixed.weights." + key + " is not a profile");
                    continue;
                }
                weights.put(p, Math.max(0, w.getInt(key)));
            }
        }
        if (weights.values().stream().mapToInt(Integer::intValue).sum() <= 0) {
            weights.clear();
            weights.putAll(defaultWeights());
        }

        List<String> messages = new ArrayList<>(c.getStringList("profiles.chat.messages"));
        messages.removeIf(m -> m == null || m.isBlank() || m.length() > 200);
        if (messages.isEmpty()) {
            messages = List.of("hi", "is the server lagging?", "anyone near spawn?", "brb", "gg");
        }
        List<String> commands = new ArrayList<>(c.getStringList("profiles.chat.commands"));
        commands.replaceAll(s -> s.startsWith("/") ? s.substring(1) : s);
        commands.removeIf(String::isBlank);

        return new Settings(
                maxBots,
                maxDuration,
                profile,
                defaultDuration,
                min(duration(c, "test.baseline", "10s", warnings), Duration.ofMinutes(5)),
                duration(c, "test.ramp", "30s", warnings),
                max(min(duration(c, "test.sample-every", "5s", warnings), Duration.ofMinutes(1)), Duration.ofSeconds(1)),
                base,
                viewDistance,
                c.getBoolean("bots.login-events", true),
                c.getBoolean("bots.quiet-messages", true),
                c.getBoolean("bots.chat-visible-to-players", false),
                clamp(c.getInt("spread.spacing", 32), 0, 2000, "spread.spacing", warnings),
                clamp(c.getInt("profiles.explore.max-distance", 2000), 32, 30000, "profiles.explore.max-distance", warnings),
                Math.max(0, Math.min(1, c.getDouble("profiles.explore.sprint-chance", 0.7))),
                Math.max(5, Math.min(60, c.getDouble("profiles.elytra.speed", 30))),
                clamp(c.getInt("profiles.elytra.altitude", 180), 0, 320, "profiles.elytra.altitude", warnings),
                c.getBoolean("profiles.fight.spawn-mobs-when-none", true),
                clamp(c.getInt("profiles.fight.max-spawned-per-bot", 3), 0, 20, "profiles.fight.max-spawned-per-bot", warnings),
                clamp(c.getInt("profiles.farm.search-radius", 128), 16, 1024, "profiles.farm.search-radius", warnings),
                max(duration(c, "profiles.chat.every", "30s", warnings), Duration.ofSeconds(2)),
                max(duration(c, "profiles.chat.commands-every", "90s", warnings), Duration.ofSeconds(5)),
                List.copyOf(messages),
                List.copyOf(commands),
                Map.copyOf(weights),
                c.getBoolean("sampler.enabled", true),
                clamp(c.getInt("sampler.interval-ms", 10), 2, 1000, "sampler.interval-ms", warnings),
                c.getBoolean("cleanup.restore-blocks", true),
                c.getBoolean("cleanup.remove-mobs", true),
                c.getBoolean("cleanup.remove-drops", true),
                c.getBoolean("cleanup.other-plugin-files", true),
                safeFolder(c.getString("reports.folder", "reports"), warnings),
                GUIDE_URL);
    }

    public static Map<Profile, Integer> defaultWeights() {
        Map<Profile, Integer> w = new EnumMap<>(Profile.class);
        w.put(Profile.EXPLORE, 30);
        w.put(Profile.IDLE, 20);
        w.put(Profile.BUILD, 15);
        w.put(Profile.FIGHT, 15);
        w.put(Profile.FARM, 10);
        w.put(Profile.ELYTRA, 5);
        w.put(Profile.CHAT, 5);
        return w;
    }

    private static String safeFolder(String folder, List<String> warnings) {
        if (folder == null || !folder.matches("[A-Za-z0-9_-]{1,40}")) {
            warnings.add("reports.folder must be a simple folder name, using reports");
            return "reports";
        }
        return folder;
    }

    private static Duration duration(ConfigurationSection c, String path, String fallback, List<String> warnings) {
        Duration d = Durations.parse(c.getString(path, fallback));
        if (d == null) {
            warnings.add(path + " is not a duration like 30s or 5m, using " + fallback);
            d = Durations.parse(fallback);
        }
        return d;
    }

    private static int clamp(int value, int lo, int hi, String path, List<String> warnings) {
        if (value < lo || value > hi) {
            int fixed = Math.max(lo, Math.min(hi, value));
            warnings.add(path + " must be between " + lo + " and " + hi + ", using " + fixed);
            return fixed;
        }
        return value;
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private static Duration max(Duration a, Duration b) {
        return a.compareTo(b) >= 0 ? a : b;
    }
}
