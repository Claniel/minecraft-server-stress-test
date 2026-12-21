package io.github.claniel.stresstest.report;

import io.github.claniel.stresstest.metrics.Sample;
import io.github.claniel.stresstest.metrics.Stats;
import java.util.ArrayList;
import java.util.List;

/**
 * What the samples mean: the baseline, the peak load, and the bot count where
 * the server could no longer keep up with 20 ticks per second.
 */
public record Analysis(
        double baselineMspt,
        double baselineTps,
        int peakBots,
        double msptMean,
        double msptP95,
        double msptMax,
        double tpsMin,
        int chunksPeak,
        int entitiesPeak,
        long memoryPeakMb,
        long memoryMaxMb,
        int newChunks,
        int blockChanges,
        double waitingShare,
        double overheadMs,
        Integer lagAtBots,
        Double lagAtSeconds,
        Integer spikesAtBots,
        Integer estimateBots,
        Double estimateR2) {

    /** 50 ms per tick is the limit for 20 ticks per second. */
    public static final double LIMIT_MS = 50.0;

    public static final String BASELINE = "baseline";
    public static final String BOTS = "bots";

    public static Analysis of(List<Sample> samples) {
        List<Sample> base = new ArrayList<>();
        List<Sample> load = new ArrayList<>();
        for (Sample s : samples) {
            if (s.ticks() == 0) {
                continue;
            }
            (BASELINE.equals(s.phase()) ? base : load).add(s);
        }
        double baseMspt = weightedMspt(base);
        double baseTps = base.isEmpty() ? 0 : base.stream().mapToDouble(Sample::tps).average().orElse(0);

        int peakBots = 0;
        double p95 = 0;
        double max = 0;
        double tpsMin = load.isEmpty() ? 0 : 20;
        int chunks = 0;
        int entities = 0;
        long memory = 0;
        long memoryMax = 0;
        int newChunks = 0;
        int blocks = 0;
        double waiting = 0;
        double overhead = 0;
        long ticks = 0;
        Integer lagBots = null;
        Double lagAt = null;
        Integer spikeBots = null;
        for (Sample s : load) {
            peakBots = Math.max(peakBots, s.bots());
            p95 = Math.max(p95, s.msptP95());
            max = Math.max(max, s.msptMax());
            tpsMin = Math.min(tpsMin, s.tps());
            chunks = Math.max(chunks, s.chunks());
            entities = Math.max(entities, s.entities());
            memory = Math.max(memory, s.memoryUsedMb());
            memoryMax = Math.max(memoryMax, s.memoryMaxMb());
            newChunks += s.newChunks();
            blocks += s.blockChanges();
            waiting += s.waitingBots() * s.ticks();
            overhead += s.overheadMs() * s.ticks();
            ticks += s.ticks();
            if (lagBots == null && s.bots() > 0 && s.mspt() > LIMIT_MS) {
                lagBots = s.bots();
                lagAt = s.t();
            }
            if (spikeBots == null && s.bots() > 0 && s.msptP95() > LIMIT_MS) {
                spikeBots = s.bots();
            }
        }
        for (Sample s : base) {
            memoryMax = Math.max(memoryMax, s.memoryMaxMb());
        }

        Integer estimate = null;
        Double r2 = null;
        if (lagBots == null && load.size() >= 3) {
            double[] x = load.stream().mapToDouble(Sample::bots).toArray();
            double[] y = load.stream().mapToDouble(Sample::mspt).toArray();
            double[] fit = Stats.linearFit(x, y);
            if (fit != null && fit[1] > 0 && fit[2] >= 0.5) {
                double bots = (LIMIT_MS - fit[0]) / fit[1];
                if (bots > peakBots && bots <= peakBots * 10.0) {
                    estimate = (int) Math.floor(bots);
                    r2 = Stats.round(fit[2], 2);
                }
            }
        }
        return new Analysis(
                Stats.round(baseMspt, 2), Stats.round(baseTps, 2), peakBots,
                Stats.round(weightedMspt(load), 2), Stats.round(p95, 2), Stats.round(max, 2), Stats.round(tpsMin, 2),
                chunks, entities, memory, memoryMax, newChunks, blocks,
                ticks == 0 ? 0 : Stats.round(waiting / ticks, 3),
                ticks == 0 ? 0 : Stats.round(overhead / ticks, 3),
                lagBots, lagAt, spikeBots, estimate, r2);
    }

    private static double weightedMspt(List<Sample> samples) {
        double sum = 0;
        long ticks = 0;
        for (Sample s : samples) {
            sum += s.mspt() * s.ticks();
            ticks += s.ticks();
        }
        return ticks == 0 ? 0 : sum / ticks;
    }

    /** One sentence for chat, the console and the top of the report. */
    public String headline() {
        if (peakBots == 0) {
            return "No bots joined, so there is nothing to measure.";
        }
        if (lagAtBots != null) {
            return String.format("MSPT went over 50 ms (below 20 TPS) at %d bots.", lagAtBots);
        }
        String base = String.format("The server kept 20 TPS with up to %d bots (mean %.1f ms per tick, slowest window p95 %.1f ms).",
                peakBots, msptMean, msptP95);
        if (estimateBots != null) {
            base += String.format(" A straight line through the samples reaches 50 ms at about %d bots (estimate).", estimateBots);
        }
        return base;
    }
}
