package io.github.claniel.stresstest.bridge;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/**
 * The small part of the plugin that touches server internals. There is one
 * implementation per Minecraft version, built with paperweight-userdev.
 *
 * <p>Every method must be called on the main server thread.
 */
public interface BotBridge {

    /** The Minecraft version this implementation was compiled against. */
    String target();

    /**
     * Create a server side player with an in memory connection and add it to
     * the server like a normal login. Nothing is opened on the network.
     */
    Player spawn(String name, UUID id, Location at, int viewDistance);

    /** Remove the bot, like a player that closed the game. */
    void remove(Player bot, String reason);

    /** True if this player was created by {@link #spawn}. */
    boolean isBot(Player player);

    /**
     * Answer what a real client would answer since the last tick: teleport
     * confirmations, keep alive replies and knockback.
     */
    ClientUpdate clientTick(Player bot);

    /** Send one movement packet, like a client does when the player moves or turns. */
    void move(Player bot, double x, double y, double z, float yaw, float pitch, boolean onGround, boolean horizontalCollision);

    /** Send the end of a client tick. A client sends one 20 times a second. */
    void endClientTick(Player bot);

    /** The per connection work the server does every tick for each player. */
    void serverTick(Player bot);

    /** Right click a block face with the item in the main hand, through the normal packet handler. */
    void useItemOn(Player bot, Block block, BlockFace face);

    /** Press the respawn button. */
    void respawn(Player bot);

    /** Packets the server tried to send to this bot so far. */
    long packetsSent(Player bot);

    /** Files the server keeps for this player: data, stats and advancements. */
    List<Path> playerFiles(UUID id);

    /** Forget the bot in the server's name cache (usercache.json). Returns true if it was there. */
    boolean forget(UUID id, String name);
}
