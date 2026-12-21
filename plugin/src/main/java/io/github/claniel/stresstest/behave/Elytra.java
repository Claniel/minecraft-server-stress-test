package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.Spread;
import io.github.claniel.stresstest.run.Bot;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;

/**
 * Fast travel in straight lines at a fixed height, at elytra and rocket speed.
 * This is the hardest case for chunk loading and generation.
 */
final class Elytra implements Behaviour {

    private float bearing;
    private double altitude;
    private long nextTurn;

    @Override
    public void start(Bot bot, RunContext run) {
        bearing = Spread.bearing(bot.index);
        World world = bot.player.getWorld();
        double top = world.getMaxHeight() - 4;
        altitude = world.getEnvironment() == World.Environment.NETHER
                ? Math.min(top, 132) : Math.min(top, run.settings().elytraAltitude());
        bot.player.getInventory().setChestplate(new ItemStack(Material.ELYTRA));
        prepare(bot);
        nextTurn = run.tick() + bot.random.nextInt(300, 900);
    }

    private static void prepare(Bot bot) {
        if (!bot.player.getAllowFlight()) {
            bot.player.setAllowFlight(true);
        }
        if (!bot.player.isFlying()) {
            bot.player.setFlying(true);
        }
    }

    @Override
    public void tick(Bot bot, RunContext run) {
        bot.stop();
        long now = run.tick();
        if (now % 20 == 0) {
            prepare(bot);
        }
        if (now >= nextTurn) {
            nextTurn = now + bot.random.nextInt(300, 900);
            if (bot.distanceFromHome() > run.settings().exploreMaxDistance()) {
                bearing = Bot.yawTowards(bot.home.getX() - bot.motor.x, bot.home.getZ() - bot.motor.z);
            } else {
                bearing += (float) bot.random.nextDouble(-45, 45);
            }
        }
        double speed = run.settings().elytraSpeed() / 20.0;
        float pitch;
        if (bot.motor.horizontalCollision || bot.motor.y < altitude - 3) {
            pitch = -40;
        } else if (bot.motor.y > altitude + 3) {
            pitch = 25;
        } else {
            pitch = 0;
        }
        bot.yaw = bearing;
        bot.pitch = pitch;
        bot.flying = true;
        bot.flySpeed = speed;
    }
}
