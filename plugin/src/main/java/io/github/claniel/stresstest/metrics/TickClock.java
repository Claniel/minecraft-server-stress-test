package io.github.claniel.stresstest.metrics;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.destroystokyo.paper.event.server.ServerTickStartEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Times every server tick with Paper's tick events. Keeps the durations of
 * the current sample window and tells the main thread sampler when a tick is
 * running (time between ticks is idle time, not lag).
 */
public final class TickClock implements Listener {

    private double[] window = new double[2048];
    private int size;
    private volatile boolean inTick;
    private long ticks;

    @EventHandler(priority = EventPriority.LOWEST)
    public void onStart(ServerTickStartEvent event) {
        inTick = true;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEnd(ServerTickEndEvent event) {
        inTick = false;
        ticks++;
        if (size == window.length) {
            window = java.util.Arrays.copyOf(window, window.length * 2);
        }
        window[size++] = event.getTickDuration();
    }

    public boolean inTick() {
        return inTick;
    }

    public long ticks() {
        return ticks;
    }

    /** The tick durations (ms) since the last call, and start a new window. */
    public double[] drain() {
        double[] out = java.util.Arrays.copyOf(window, size);
        size = 0;
        return out;
    }
}
