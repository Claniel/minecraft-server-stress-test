package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.bridge.BotBridge;
import io.github.claniel.stresstest.config.Settings;
import io.github.claniel.stresstest.run.Bot;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/** What a behaviour may use from the running test. */
public interface RunContext {

    /** Ticks since the bots started. */
    long tick();

    Settings settings();

    BotBridge bridge();

    /** Remember an entity the test created, so the cleanup removes it. */
    void track(Entity entity);

    /** A farm or redstone spot for this bot, or null if none was found. */
    Location farmFor(Bot bot);

    /** Send a chat message as the bot. */
    void chat(Bot bot, String message);

    /** Run a command as the bot, the way a typed command is run. */
    void command(Bot bot, String command);
}
