package io.github.claniel.stresstest.report;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Plain advice from the numbers. Every hint points to the optimization guide. */
public final class Hints {

    /** A short title and one or two sentences. */
    public record Hint(String id, String title, String text) {
    }

    /** Facts about the server that the advice depends on. */
    public record Facts(int viewDistance, int simulationDistance, boolean sparkPresent) {
    }

    private Hints() {
    }

    public static List<Hint> of(Analysis a, Facts f, Map<String, Integer> plugins, Map<String, Integer> parts, int samples) {
        List<Hint> out = new ArrayList<>();
        if (a.peakBots() == 0) {
            out.add(new Hint("no-bots", "No bots joined",
                    "Check the console: another plugin may have refused the logins (see the refused count above)."));
            return out;
        }
        if (a.lagAtBots() != null) {
            out.add(new Hint("lag", "Below 20 TPS at " + a.lagAtBots() + " bots",
                    "Real players cost a little more than bots, because the server also encodes and sends their packets."
                            + " Plan for fewer players than this, or fix the biggest costs below first."));
        } else {
            double headroom = Math.max(0, 100 - a.msptMean() * 2);
            out.add(new Hint("headroom", String.format("About %.0f%% of the tick time was still free", headroom),
                    "The mean tick took " + a.msptMean() + " ms of the 50 ms budget with " + a.peakBots()
                            + " bots. Try a larger count to find the limit."));
        }
        if (a.waitingShare() > 0.05 || a.newChunks() > 50L * a.peakBots()) {
            out.add(new Hint("pregenerate", "Chunk generation is a big cost",
                    String.format("%d new chunks were generated and bots waited for terrain %.0f%% of the time."
                                    + " Pre-generate the world (for example with Chunky) and set a world border.",
                            a.newChunks(), a.waitingShare() * 100)));
        }
        if (f.viewDistance() > 10) {
            out.add(new Hint("view-distance", "View distance " + f.viewDistance(),
                    "Every player keeps about " + (2 * f.viewDistance() + 1) * (2 * f.viewDistance() + 1)
                            + " chunks loaded. Busy servers often use 8 to 10, with simulation distance 4 to 6."));
        }
        if (f.simulationDistance() > 8) {
            out.add(new Hint("simulation-distance", "Simulation distance " + f.simulationDistance(),
                    "Chunks this close to a player tick: mobs, crops and redstone. 4 to 6 saves a lot of tick time."));
        }
        if (a.peakBots() > 0 && a.entitiesPeak() > 100L * a.peakBots()) {
            out.add(new Hint("entities", a.entitiesPeak() + " entities at the peak",
                    "That is more than 100 per bot. Look at mob caps, entity activation range and item merge settings."));
        }
        if (a.memoryMaxMb() > 0 && a.memoryPeakMb() > 0.85 * a.memoryMaxMb()) {
            out.add(new Hint("memory", "Memory was close to the limit",
                    "The heap reached " + a.memoryPeakMb() + " of " + a.memoryMaxMb()
                            + " MB. Give the server more memory (-Xmx) or lower the view distance, and use the recommended JVM flags."));
        }
        if (samples > 0) {
            plugins.entrySet().stream()
                    .filter(e -> e.getValue() * 100.0 / samples >= 5)
                    .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()))
                    .limit(3)
                    .forEach(e -> out.add(new Hint("plugin", "Plugin " + e.getKey(),
                            String.format("It used about %.0f%% of the tick time during the test.", e.getValue() * 100.0 / samples)
                                    + " Check its settings, or test without it to compare.")));
            double entities = share(parts, samples, "entities", "mob AI and pathfinding");
            if (entities >= 25) {
                out.add(new Hint("entity-ticking", String.format("Entities took %.0f%% of the tick", entities),
                        "Lower entity activation ranges and mob caps, and look for mob farms with too many mobs."));
            }
            double blocks = share(parts, samples, "block entities", "redstone", "block and fluid ticks");
            if (blocks >= 20) {
                out.add(new Hint("block-ticking", String.format("Block entities and redstone took %.0f%% of the tick", blocks),
                        "Hoppers, furnaces and redstone clocks add up. Paper has hopper and redstone settings that help."));
            }
            double spawning = share(parts, samples, "chunk ticks and mob spawning");
            if (spawning >= 20) {
                out.add(new Hint("mob-spawning", String.format("Chunk ticks and mob spawning took %.0f%% of the tick", spawning),
                        "A smaller simulation distance and lower spawn limits make this cheaper."));
            }
        }
        if (a.overheadMs() >= 1) {
            out.add(new Hint("overhead", "The bot logic itself", String.format(
                    "Moving and steering the bots took %.2f ms per tick. It is part of the numbers above; real players do that work on their own computers.",
                    a.overheadMs())));
        }
        out.add(new Hint("profile", "Want more detail?", f.sparkPresent()
                ? "spark is installed: run /spark profiler start before the next test and /spark profiler stop after it."
                : "Install spark and run /spark profiler start during the next test for a full profile."));
        return out;
    }

    private static double share(Map<String, Integer> parts, int samples, String... keys) {
        int n = 0;
        for (String k : keys) {
            n += parts.getOrDefault(k, 0);
        }
        return samples == 0 ? 0 : n * 100.0 / samples;
    }
}
