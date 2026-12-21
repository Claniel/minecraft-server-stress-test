package io.github.claniel.stresstest.metrics;

/**
 * One measurement window.
 *
 * @param t             seconds since the test started (the baseline is at the start)
 * @param phase         baseline or bots
 * @param bots          bots online at the end of the window
 * @param players       real players online
 * @param ticks         ticks in the window
 * @param mspt          mean milliseconds per tick
 * @param msptP95       95th percentile
 * @param msptMax       slowest tick
 * @param tps           ticks per second in the window, at most 20
 * @param chunks        loaded chunks in all worlds
 * @param entities      entities in all worlds
 * @param blockEntities block entities (tile entities) in all worlds
 * @param memoryUsedMb  used Java heap
 * @param memoryMaxMb   maximum Java heap
 * @param newChunks     chunks generated for the first time in the window
 * @param blockChanges  blocks broken or placed by bots in the window
 * @param packetsPerSecond packets the server tried to send to bots
 * @param botSpeed      average blocks per second a bot moved
 * @param waitingBots   share of bots that waited for a chunk to load, 0 to 1
 * @param overheadMs    time per tick spent in this plugin's own bot logic
 * @param sparkMspt     spark's 10 second mean MSPT, or -1 without spark
 * @param sparkTps      spark's 10 second TPS, or -1
 * @param sparkCpu      spark's 10 second process CPU use, 0 to 1, or -1
 */
public record Sample(
        double t,
        String phase,
        int bots,
        int players,
        int ticks,
        double mspt,
        double msptP95,
        double msptMax,
        double tps,
        int chunks,
        int entities,
        int blockEntities,
        long memoryUsedMb,
        long memoryMaxMb,
        int newChunks,
        int blockChanges,
        double packetsPerSecond,
        double botSpeed,
        double waitingBots,
        double overheadMs,
        double sparkMspt,
        double sparkTps,
        double sparkCpu) {
}
