package io.github.claniel.stresstest.report;

import io.github.claniel.stresstest.metrics.Sample;
import java.util.List;
import java.util.Map;

/** Everything one test produced. Written as JSON and Markdown by {@link ReportWriter}. */
public record Report(
        String pluginVersion,
        Map<String, Object> server,
        Map<String, Object> test,
        List<Sample> samples,
        Analysis analysis,
        int samplerSamples,
        int samplerIntervalMs,
        Map<String, Integer> plugins,
        Map<String, Integer> parts,
        Map<String, Object> cleanup,
        List<Hints.Hint> hints,
        String guideUrl) {
}
