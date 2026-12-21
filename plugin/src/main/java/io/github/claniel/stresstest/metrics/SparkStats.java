package io.github.claniel.stresstest.metrics;

import me.lucko.spark.api.Spark;
import me.lucko.spark.api.SparkProvider;
import me.lucko.spark.api.statistic.StatisticWindow;
import me.lucko.spark.api.statistic.misc.DoubleAverageInfo;
import me.lucko.spark.api.statistic.types.DoubleStatistic;
import me.lucko.spark.api.statistic.types.GenericStatistic;

/** Numbers from spark, when it is installed (Paper also ships it built in). Only loaded if spark is there. */
public final class SparkStats {

    private final Spark spark;

    SparkStats(Spark spark) {
        this.spark = spark;
    }

    /** Returns null if spark is not loaded. */
    public static SparkStats connect() {
        try {
            return new SparkStats(SparkProvider.get());
        } catch (IllegalStateException | LinkageError e) {
            return null;
        }
    }

    public double mspt() {
        GenericStatistic<DoubleAverageInfo, StatisticWindow.MillisPerTick> s = spark.mspt();
        return s == null ? -1 : s.poll(StatisticWindow.MillisPerTick.SECONDS_10).mean();
    }

    public double tps() {
        DoubleStatistic<StatisticWindow.TicksPerSecond> s = spark.tps();
        return s == null ? -1 : s.poll(StatisticWindow.TicksPerSecond.SECONDS_10);
    }

    public double cpu() {
        return spark.cpuProcess().poll(StatisticWindow.CpuUsage.SECONDS_10);
    }
}
