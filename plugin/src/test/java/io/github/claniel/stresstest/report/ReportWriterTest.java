package io.github.claniel.stresstest.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.claniel.stresstest.metrics.Sample;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportWriterTest {

    static Report report() {
        var samples = Samples.rising(0.5);
        Analysis a = Analysis.of(samples);
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("name", "Paper 26.3");
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("profile", "mixed");
        test.put("botsRequested", 100);
        test.put("duration", "60s");
        test.put("ramp", "30s");
        test.put("baseline", "10s");
        test.put("world", "world");
        test.put("centerX", 0);
        test.put("centerZ", 0);
        test.put("radius", 180);
        test.put("startedAt", "2026-01-01T00:00:00Z");
        test.put("endedAt", "2026-01-01T00:01:10Z");
        test.put("endReason", "time is up");
        test.put("botsJoined", 100);
        test.put("botsRefused", 0);
        test.put("botsLost", 0);
        Map<String, Object> cleanup = new LinkedHashMap<>();
        cleanup.put("botsRemoved", 100);
        cleanup.put("filesDeleted", 0);
        cleanup.put("nameCacheEntries", 100);
        cleanup.put("blocksRestored", 12);
        cleanup.put("mobsRemoved", 3);
        cleanup.put("itemsRemoved", 9);
        cleanup.put("filesLeft", 0);
        Map<String, Integer> plugins = Map.of("SlowPlugin", 300);
        Map<String, Integer> parts = Map.of("entities", 400, "players", 200, "chunk system", 100);
        List<Hints.Hint> hints = Hints.of(a, new Hints.Facts(12, 10, false), plugins, parts, 1000);
        return new Report("1.0.0", server, test, samples, a, 1000, 10, plugins, parts, cleanup, hints,
                "https://claniel.github.io/minecraft-server-optimization/");
    }

    @Test
    void writesJsonAndMarkdown(@TempDir Path dir) throws Exception {
        List<Path> files = ReportWriter.write(dir, "20260101-000000-mixed-100", report());
        assertEquals(2, files.size());
        JsonObject json = JsonParser.parseString(Files.readString(files.get(0))).getAsJsonObject();
        assertEquals("server-stress-test-report/1", json.get("format").getAsString());
        assertEquals(12, json.getAsJsonArray("samples").size());
        assertEquals(100, json.getAsJsonObject("summary").get("lagAtBots").getAsInt());
        assertEquals(40.0, json.getAsJsonObject("tickTime").getAsJsonObject("parts").get("entities").getAsDouble());
        assertEquals(30.0, json.getAsJsonObject("tickTime").getAsJsonObject("plugins").get("SlowPlugin").getAsDouble());
        assertTrue(json.get("guide").getAsString().startsWith("https://claniel.github.io/"));

        String md = Files.readString(files.get(1));
        assertTrue(md.startsWith("# Server stress test report"));
        assertTrue(md.contains("MSPT first went over 50 ms at **100 bots**"));
        assertTrue(md.contains("| SlowPlugin | 30.0% |"));
        assertTrue(md.contains("(https://claniel.github.io/minecraft-server-optimization/)"));
    }

    @Test
    void markdownHasBotsSparkAndCleanHintTitles() {
        Report base = report();
        List<Sample> withSpark = new ArrayList<>();
        for (Sample s : base.samples()) {
            withSpark.add(new Sample(s.t(), s.phase(), s.bots(), s.players(), s.ticks(), s.mspt(), s.msptP95(),
                    s.msptMax(), s.tps(), s.chunks(), s.entities(), s.blockEntities(), s.memoryUsedMb(), s.memoryMaxMb(),
                    s.newChunks(), s.blockChanges(), s.packetsPerSecond(), s.botSpeed(), s.waitingBots(), s.overheadMs(),
                    s.mspt() + 0.25, 20, 0.42));
        }
        Map<String, Object> test = new LinkedHashMap<>(base.test());
        Map<String, Object> bot = new LinkedHashMap<>();
        bot.put("name", "Bot_Test01");
        bot.put("profile", "explore");
        bot.put("joined", true);
        bot.put("movedBlocks", 250.1);
        bot.put("deaths", 1);
        bot.put("waitingShare", 0.012);
        bot.put("left", null);
        test.put("bots", List.of(bot));
        Report r = new Report(base.pluginVersion(), base.server(), test, withSpark, base.analysis(), base.samplerSamples(),
                base.samplerIntervalMs(), base.plugins(), base.parts(), base.cleanup(),
                List.of(new Hints.Hint("profile", "Want more detail?", "Run a profiler.")), base.guideUrl());
        String md = ReportWriter.markdown(r);
        assertTrue(md.contains("  spark   cpu"), md);
        assertTrue(md.contains("   5.25   42%"), md);
        assertTrue(md.contains("| Bot_Test01 | explore | 250.1 | 1 | 1.2% | at the end |"), md);
        assertTrue(md.contains("- **Want more detail?** Run a profiler."), md);
        assertFalse(md.contains("?."), md);

        String plain = ReportWriter.markdown(base);
        assertFalse(plain.contains("spark   cpu"), "no spark columns without spark numbers");
    }

    @Test
    void reportTextHasNoLongDashes() {
        Report r = report();
        for (String text : new String[] {ReportWriter.markdown(r), ReportWriter.json(r)}) {
            assertFalse(text.contains("\u2014"));
            assertFalse(text.contains("\u2013"));
            assertFalse(text.contains(" -" + "- "));
        }
    }

    @Test
    void percentagesAreSorted() {
        Map<String, Double> p = ReportWriter.percentages(Map.of("a", 1, "b", 3, "c", 2), 10);
        assertEquals(List.of("b", "c", "a"), List.copyOf(p.keySet()));
        assertEquals(30.0, p.get("b"));
    }
}
