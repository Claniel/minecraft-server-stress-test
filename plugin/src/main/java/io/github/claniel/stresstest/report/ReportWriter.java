package io.github.claniel.stresstest.report;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.claniel.stresstest.metrics.Sample;
import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Turns a {@link Report} into JSON (for tools) and Markdown (for people). */
public final class ReportWriter {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create();

    private ReportWriter() {
    }

    /** Writes NAME.json and NAME.md into the folder and returns both paths. */
    public static List<Path> write(Path folder, String name, Report report) throws IOException {
        Files.createDirectories(folder);
        Path json = folder.resolve(name + ".json");
        Path md = folder.resolve(name + ".md");
        Files.writeString(json, json(report) + "\n", StandardCharsets.UTF_8);
        Files.writeString(md, markdown(report), StandardCharsets.UTF_8);
        return List.of(json, md);
    }

    public static String json(Report r) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", "server-stress-test-report/1");
        root.put("pluginVersion", r.pluginVersion());
        root.put("headline", r.analysis().headline());
        root.put("server", r.server());
        root.put("test", r.test());
        root.put("summary", toMap(r.analysis()));
        List<Object> samples = new ArrayList<>();
        for (Sample s : r.samples()) {
            samples.add(toMap(s));
        }
        root.put("samples", samples);
        Map<String, Object> time = new LinkedHashMap<>();
        time.put("samples", r.samplerSamples());
        time.put("intervalMs", r.samplerIntervalMs());
        time.put("parts", percentages(r.parts(), r.samplerSamples()));
        time.put("plugins", percentages(r.plugins(), r.samplerSamples()));
        root.put("tickTime", time);
        root.put("cleanup", r.cleanup());
        List<Object> hints = new ArrayList<>();
        for (Hints.Hint h : r.hints()) {
            hints.add(toMap(h));
        }
        root.put("hints", hints);
        root.put("guide", r.guideUrl());
        return GSON.toJson(root);
    }

    /** Share of samples in percent, biggest first. */
    static Map<String, Double> percentages(Map<String, Integer> counts, int samples) {
        Map<String, Double> out = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> out.put(e.getKey(), samples == 0 ? 0 : Math.round(e.getValue() * 1000.0 / samples) / 10.0));
        return out;
    }

    static Map<String, Object> toMap(Record record) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (RecordComponent c : record.getClass().getRecordComponents()) {
            try {
                out.put(c.getName(), c.getAccessor().invoke(record));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        return out;
    }

    public static String markdown(Report r) {
        Analysis a = r.analysis();
        StringBuilder md = new StringBuilder();
        md.append("# Server stress test report\n\n");
        md.append("**").append(a.headline()).append("**\n\n");

        md.append("| | |\n|---|---|\n");
        row(md, "Server", String.valueOf(r.server().get("name")));
        row(md, "Profile", r.test().get("profile") + ", " + r.test().get("botsRequested") + " bots for "
                + r.test().get("duration") + " (bots joined over " + r.test().get("ramp") + ", baseline " + r.test().get("baseline") + ")");
        row(md, "Area", "world " + r.test().get("world") + ", around " + r.test().get("centerX") + ", "
                + r.test().get("centerZ") + ", radius " + r.test().get("radius") + " blocks");
        row(md, "Started", String.valueOf(r.test().get("startedAt")));
        row(md, "Ended", r.test().get("endedAt") + " (" + r.test().get("endReason") + ")");
        row(md, "Bots", r.test().get("botsJoined") + " joined, " + r.test().get("botsRefused") + " refused at login, "
                + r.test().get("botsLost") + " kicked or lost");
        md.append('\n');

        md.append("## Summary\n\n");
        md.append("| Measure | Without bots | With bots |\n|---|---:|---:|\n");
        md.append(String.format(Locale.ROOT, "| MSPT, mean | %.2f ms | %.2f ms |%n", a.baselineMspt(), a.msptMean()));
        md.append(String.format(Locale.ROOT, "| MSPT, p95 of the worst window | | %.2f ms |%n", a.msptP95()));
        md.append(String.format(Locale.ROOT, "| Slowest tick | | %.1f ms |%n", a.msptMax()));
        md.append(String.format(Locale.ROOT, "| TPS | %.2f | %.2f lowest |%n", a.baselineTps(), a.tpsMin()));
        md.append(String.format(Locale.ROOT, "| Most bots online | | %d |%n", a.peakBots()));
        md.append(String.format(Locale.ROOT, "| Loaded chunks, peak | | %d |%n", a.chunksPeak()));
        md.append(String.format(Locale.ROOT, "| Entities, peak | | %d |%n", a.entitiesPeak()));
        md.append(String.format(Locale.ROOT, "| Heap used, peak | | %d of %d MB |%n", a.memoryPeakMb(), a.memoryMaxMb()));
        md.append(String.format(Locale.ROOT, "| New chunks generated | | %d |%n", a.newChunks()));
        md.append(String.format(Locale.ROOT, "| Blocks changed by bots | | %d |%n", a.blockChanges()));
        md.append(String.format(Locale.ROOT, "| Bots waiting for terrain | | %.1f%% |%n", a.waitingShare() * 100));
        md.append(String.format(Locale.ROOT, "| Bot logic, per tick | | %.2f ms |%n", a.overheadMs()));
        md.append('\n');
        if (a.lagAtBots() != null) {
            md.append(String.format(Locale.ROOT, "MSPT first went over 50 ms at **%d bots**, %.0f seconds into the test.%n%n", a.lagAtBots(), a.lagAtSeconds()));
        } else if (a.estimateBots() != null) {
            md.append(String.format(Locale.ROOT, "MSPT stayed under 50 ms. A straight line through the samples (r² %.2f) reaches 50 ms at about **%d bots**. That is an estimate, not a measurement.%n%n",
                    a.estimateR2(), a.estimateBots()));
        }
        if (a.spikesAtBots() != null) {
            md.append(String.format(Locale.ROOT, "The first lag spikes (p95 over 50 ms) came at %d bots.%n%n", a.spikesAtBots()));
        }

        md.append("## Over time\n\n");
        md.append("One row per sample. The bar is the mean MSPT, a full bar is 50 ms.\n\n");
        boolean spark = r.samples().stream().anyMatch(s -> s.sparkMspt() >= 0);
        if (spark) {
            md.append("The spark columns are spark's own 10 second MSPT mean and the CPU use of the server process.\n\n");
        }
        md.append("```text\n");
        md.append(String.format(Locale.ROOT, "%6s %5s %7s %7s %6s %7s %8s %6s", "time", "bots", "mspt", "p95", "tps", "chunks", "entities", "new"));
        if (spark) {
            md.append(String.format(Locale.ROOT, " %7s %5s", "spark", "cpu"));
        }
        md.append(String.format(Locale.ROOT, "  %s%n", "mspt"));
        for (Sample s : r.samples()) {
            int bar = (int) Math.round(Math.min(s.mspt(), 50) / 50.0 * 20);
            String over = s.mspt() > 50 ? "!" : "";
            md.append(String.format(Locale.ROOT, "%5.0fs %5d %7.2f %7.2f %6.2f %7d %8d %6d", s.t(), s.bots(), s.mspt(), s.msptP95(), s.tps(),
                    s.chunks(), s.entities(), s.newChunks()));
            if (spark) {
                md.append(String.format(Locale.ROOT, " %7s %5s",
                        s.sparkMspt() >= 0 ? String.format(Locale.ROOT, "%.2f", s.sparkMspt()) : "",
                        s.sparkCpu() >= 0 ? Math.round(s.sparkCpu() * 100) + "%" : ""));
            }
            md.append("  ").append("#".repeat(bar)).append(".".repeat(20 - bar)).append(over).append('\n');
        }
        md.append("```\n\n");

        md.append("## Where the tick time went\n\n");
        if (r.samplerSamples() == 0) {
            md.append("The main thread sampler was off.\n\n");
        } else {
            md.append(String.format(Locale.ROOT, "Estimated from %d looks at the main thread while a tick was running (every %d ms).%n%n",
                    r.samplerSamples(), r.samplerIntervalMs()));
            md.append("| Part of the server | Share of tick time |\n|---|---:|\n");
            percentages(r.parts(), r.samplerSamples()).forEach((k, v) -> md.append("| ").append(k).append(" | ").append(v).append("% |\n"));
            md.append('\n');
            Map<String, Double> plugins = percentages(r.plugins(), r.samplerSamples());
            if (plugins.isEmpty()) {
                md.append("No other plugin showed up in the samples.\n\n");
            } else {
                md.append("| Plugin | Share of tick time |\n|---|---:|\n");
                plugins.forEach((k, v) -> md.append("| ").append(k).append(" | ").append(v).append("% |\n"));
                md.append('\n');
            }
        }

        md.append("## Hints\n\n");
        for (Hints.Hint h : r.hints()) {
            String title = h.title();
            boolean ends = title.endsWith(".") || title.endsWith("?") || title.endsWith("!");
            md.append("- **").append(title).append(ends ? "** " : ".** ").append(h.text()).append('\n');
        }
        md.append("\nMore help: [Minecraft server optimization guide](").append(r.guideUrl()).append(").\n\n");

        appendBots(md, r.test());

        md.append("## Cleanup\n\n");
        Map<String, Object> c = r.cleanup();
        md.append(String.format(Locale.ROOT, "- %s bots removed, %s player files deleted, %s name cache entries removed.%n",
                c.get("botsRemoved"), c.get("filesDeleted"), c.get("nameCacheEntries")));
        md.append(String.format(Locale.ROOT, "- %s blocks restored, %s mobs and %s dropped items removed.%n",
                c.get("blocksRestored"), c.get("mobsRemoved"), c.get("itemsRemoved")));
        md.append(String.format(Locale.ROOT, "- Bot files left on disk after cleanup: %s.%n%n", c.get("filesLeft")));

        md.append("## About these numbers\n\n");
        md.append("- Bots are server side players with an in memory connection. The server runs its normal player code for them: login, movement packets, chunk loading, block changes, combat and chat.\n");
        md.append("- Packets to bots are counted and dropped instead of being encoded and sent, so real players cost a bit more (network threads and bandwidth).\n");
        md.append("- Bots never show up in the server list ping or the query protocol, so they cannot inflate player counts on server lists.\n");
        md.append("- New chunks, item drops and other plugins' data about the bots can stay after the test. Run tests on a copy of your world.\n");
        return md.toString();
    }

    private static void row(StringBuilder md, String key, String value) {
        md.append("| ").append(key).append(" | ").append(value.replace("|", "/")).append(" |\n");
    }

    /** One row per bot: what it did and why it left. */
    private static void appendBots(StringBuilder md, Map<String, Object> test) {
        if (!(test.get("bots") instanceof List<?> bots) || bots.isEmpty()) {
            return;
        }
        md.append("## Bots\n\n");
        md.append("| Bot | Profile | Moved (blocks) | Deaths | Waiting for terrain | Left |\n|---|---|---:|---:|---:|---|\n");
        for (Object o : bots) {
            if (!(o instanceof Map<?, ?> b)) {
                continue;
            }
            Object waiting = b.get("waitingShare");
            String wait = waiting instanceof Number n ? String.format(Locale.ROOT, "%.1f%%", n.doubleValue() * 100) : "";
            Object left = b.get("left");
            Object joined = b.get("joined");
            String why = left != null ? left.toString() : Boolean.FALSE.equals(joined) ? "did not join" : "at the end";
            md.append("| ").append(b.get("name")).append(" | ").append(b.get("profile")).append(" | ")
                    .append(b.get("movedBlocks")).append(" | ").append(b.get("deaths")).append(" | ")
                    .append(wait).append(" | ").append(why).append(" |\n");
        }
        md.append('\n');
    }
}
