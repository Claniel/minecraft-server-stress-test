package io.github.claniel.stresstest.report;

import io.github.claniel.stresstest.metrics.Sample;
import java.util.ArrayList;
import java.util.List;

/** Made up samples for tests. */
final class Samples {

    private Samples() {
    }

    static Sample of(double t, String phase, int bots, double mspt) {
        return new Sample(t, phase, bots, 0, 100, mspt, mspt * 1.5, mspt * 2, mspt > 50 ? 1000 / mspt : 20,
                400 + bots * 50, 100 + bots * 3, 50, 900 + bots * 10L, 4096, bots * 4, bots, bots * 40.0, 3.5, 0.02, 0.4, -1, -1, -1);
    }

    /** Baseline at 5 ms, then 10 windows with 10 more bots each, and MSPT growing by 0.5 ms per bot. */
    static List<Sample> rising(double perBot) {
        List<Sample> out = new ArrayList<>();
        out.add(of(5, Analysis.BASELINE, 0, 5));
        out.add(of(10, Analysis.BASELINE, 0, 5));
        for (int i = 1; i <= 10; i++) {
            out.add(of(10 + i * 5, Analysis.BOTS, i * 10, 5 + i * 10 * perBot));
        }
        return out;
    }
}
