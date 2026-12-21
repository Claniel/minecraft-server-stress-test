package io.github.claniel.stresstest.guard;

import io.github.claniel.stresstest.run.TestRun;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;

/** Keeps bots quiet and tidy, and feeds the running test with what bots did. */
public final class BotListener implements Listener {

    private final Predicate<UUID> isBot;
    private final Supplier<TestRun> run;
    private final boolean quiet;
    private final boolean chatVisible;

    public BotListener(Predicate<UUID> isBot, Supplier<TestRun> run, boolean quiet, boolean chatVisible) {
        this.isBot = isBot;
        this.run = run;
        this.quiet = quiet;
        this.chatVisible = chatVisible;
    }

    private boolean bot(Player p) {
        return p != null && isBot.test(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void join(PlayerJoinEvent e) {
        if (bot(e.getPlayer())) {
            if (quiet) {
                e.joinMessage(null);
            }
        } else {
            TestRun r = run.get();
            if (r != null) {
                r.playerJoined(e.getPlayer());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void quit(PlayerQuitEvent e) {
        if (bot(e.getPlayer()) && quiet) {
            e.quitMessage(null);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void kick(PlayerKickEvent e) {
        if (!bot(e.getPlayer()) || e.isCancelled()) {
            return;
        }
        if (quiet) {
            e.leaveMessage(net.kyori.adventure.text.Component.empty());
        }
        TestRun r = run.get();
        if (r != null) {
            r.botKicked(e.getPlayer(), PlainTextComponentSerializer.plainText().serialize(e.reason()));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(PlayerDeathEvent e) {
        if (!bot(e.getPlayer())) {
            return;
        }
        if (quiet) {
            e.deathMessage(null);
        }
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void advancement(PlayerAdvancementDoneEvent e) {
        if (quiet && bot(e.getPlayer())) {
            e.message(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void food(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && bot(p) && e.getFoodLevel() < p.getFoodLevel()) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void chat(AsyncChatEvent e) {
        if (!chatVisible && bot(e.getPlayer())) {
            e.viewers().removeIf(v -> v instanceof Player p && !bot(p));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void blockBreak(BlockBreakEvent e) {
        TestRun r = run.get();
        if (r != null && bot(e.getPlayer())) {
            r.blockChanged(e.getBlock(), e.getBlock().getBlockData(), org.bukkit.Material.AIR);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void blockPlace(BlockPlaceEvent e) {
        TestRun r = run.get();
        if (r != null && bot(e.getPlayer())) {
            r.blockChanged(e.getBlockPlaced(), e.getBlockReplacedState().getBlockData(), e.getBlockPlaced().getType());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drops(BlockDropItemEvent e) {
        TestRun r = run.get();
        if (r != null && bot(e.getPlayer())) {
            for (Item item : e.getItems()) {
                r.track(item);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void chunk(ChunkLoadEvent e) {
        if (e.isNewChunk()) {
            TestRun r = run.get();
            if (r != null) {
                r.newChunk();
            }
        }
    }
}
