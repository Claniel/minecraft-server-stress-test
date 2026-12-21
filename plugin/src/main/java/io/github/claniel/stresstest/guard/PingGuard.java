package io.github.claniel.stresstest.guard;

import com.destroystokyo.paper.event.server.GS4QueryEvent;
import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Keeps bots out of the server list ping and the query protocol: not in the
 * player count and not in the player sample. Server list websites read exactly
 * these, so bots can never be used to fake a player count there.
 *
 * <p>It runs first (to remove the bots from what the server prepared) and last
 * (in case another plugin set the count back to the raw online count). The
 * count is never higher than the real players online at that moment.
 */
public final class PingGuard implements Listener {

    /** Online players at this moment: everyone and real players only. */
    public record Counts(int everyone, int real) {
        public int bots() {
            return everyone - real;
        }
    }

    private final Predicate<UUID> isBot;
    private final Predicate<String> isBotName;
    private final Supplier<Collection<? extends Player>> online;

    public PingGuard(Predicate<UUID> isBot, Predicate<String> isBotName) {
        this(isBot, isBotName, Bukkit::getOnlinePlayers);
    }

    PingGuard(Predicate<UUID> isBot, Predicate<String> isBotName, Supplier<Collection<? extends Player>> online) {
        this.isBot = isBot;
        this.isBotName = isBotName;
        this.online = online;
    }

    Counts counts() {
        int everyone = 0;
        int real = 0;
        for (Player p : online.get()) {
            everyone++;
            if (!isBot.test(p.getUniqueId())) {
                real++;
            }
        }
        return new Counts(everyone, real);
    }

    /**
     * The player count to show. First pass: never more than the real players.
     * Last pass: if a plugin put back the full online count (bots included), take the bots out again.
     */
    static int fixCount(int shown, Counts counts, boolean first) {
        if (counts.bots() <= 0) {
            return shown;
        }
        if (first) {
            return Math.max(0, Math.min(shown, counts.real()));
        }
        return shown == counts.everyone() ? counts.real() : shown;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void pingFirst(PaperServerListPingEvent event) {
        scrub(event, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void pingLast(PaperServerListPingEvent event) {
        scrub(event, false);
    }

    void scrub(PaperServerListPingEvent event, boolean first) {
        // The older getPlayerSample() is a view of this same list.
        event.getListedPlayers().removeIf(p -> isBot.test(p.id()) || isBotName.test(p.name()));
        event.setNumPlayers(fixCount(event.getNumPlayers(), counts(), first));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void queryFirst(GS4QueryEvent event) {
        scrub(event, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void queryLast(GS4QueryEvent event) {
        scrub(event, false);
    }

    void scrub(GS4QueryEvent event, boolean first) {
        GS4QueryEvent.QueryResponse response = event.getResponse();
        List<String> names = new ArrayList<>(response.getPlayers());
        boolean changed = names.removeIf(isBotName);
        int count = fixCount(response.getCurrentPlayers(), counts(), first);
        if (changed || count != response.getCurrentPlayers()) {
            event.setResponse(response.toBuilder().clearPlayers().players(names).currentPlayers(count).build());
        }
    }
}
