package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.run.Bot;
import org.bukkit.Location;

/**
 * Goes to a farm or redstone spot (hoppers, furnaces, spawners, crafters or
 * many animals in a chunk) and stays near it, like a player waiting at a farm.
 * Their presence keeps the area loaded and ticking.
 */
final class Farm implements Behaviour {

    private Location spot;
    private double goalX;
    private double goalZ;
    private long moveAt;
    private final Idle idle = new Idle();

    @Override
    public void start(Bot bot, RunContext run) {
        spot = run.farmFor(bot);
        if (spot != null) {
            bot.home = spot.clone();
            bot.player.teleportAsync(spot);
        }
        goalX = bot.motor.x;
        goalZ = bot.motor.z;
    }

    @Override
    public void tick(Bot bot, RunContext run) {
        long now = run.tick();
        if (now >= moveAt) {
            moveAt = now + bot.random.nextInt(100, 300);
            goalX = bot.home.getX() + bot.random.nextDouble(-5, 5);
            goalZ = bot.home.getZ() + bot.random.nextDouble(-5, 5);
        }
        if (bot.distanceTo(goalX, goalZ) > 1) {
            bot.walkTo(goalX, goalZ, false);
        } else {
            idle.tick(bot, run);
        }
    }
}
