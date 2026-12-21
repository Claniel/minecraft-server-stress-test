package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.run.Bot;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Monster;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Hunts hostile mobs nearby and fights them with a sword. When there are no
 * mobs for a while it can spawn a husk to fight (counted and removed after the
 * test), so the profile also works in the day or with mob spawning off.
 */
final class Fight implements Behaviour {

    private Monster target;
    private int searchIn;
    private int idleTicks;
    private int spawned;
    private double wanderX;
    private double wanderZ;

    @Override
    public void start(Bot bot, RunContext run) {
        PlayerInventory inv = bot.player.getInventory();
        inv.setItem(0, new ItemStack(Material.IRON_SWORD));
        inv.setHeldItemSlot(0);
        inv.setHelmet(new ItemStack(Material.IRON_HELMET));
        inv.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
        inv.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
        inv.setBoots(new ItemStack(Material.IRON_BOOTS));
        wanderX = bot.motor.x;
        wanderZ = bot.motor.z;
    }

    @Override
    public void tick(Bot bot, RunContext run) {
        if (target != null && (!target.isValid() || target.isDead()
                || target.getWorld() != bot.player.getWorld() || bot.distanceTo(target.getX(), target.getZ()) > 32)) {
            target = null;
        }
        if (target == null && --searchIn <= 0) {
            searchIn = 20;
            target = nearest(bot);
        }
        if (target == null) {
            idleTicks++;
            wander(bot);
            if (idleTicks > 200 && run.settings().spawnMobs() && spawned < run.settings().maxMobsPerBot()) {
                spawnOne(bot, run);
                idleTicks = 0;
            }
            return;
        }
        idleTicks = 0;
        Location eye = target.getEyeLocation();
        double distance = bot.distanceTo(target.getX(), target.getZ());
        if (distance > 2.6) {
            bot.walkTo(target.getX(), target.getZ(), distance > 6);
            bot.lookAt(eye.getX(), eye.getY(), eye.getZ());
        } else {
            bot.stop();
            bot.lookAt(eye.getX(), eye.getY(), eye.getZ());
            if (bot.player.getAttackCooldown() >= 0.95f) {
                bot.player.attack(target);
                bot.player.swingMainHand();
            }
            bot.jump = bot.player.isInWater();
        }
    }

    private static Monster nearest(Bot bot) {
        Monster best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity e : bot.player.getNearbyEntities(16, 8, 16)) {
            if (e instanceof Monster m && !m.isDead() && m.customName() == null) {
                double d = e.getLocation().distanceSquared(bot.player.getLocation());
                if (d < bestDistance) {
                    bestDistance = d;
                    best = m;
                }
            }
        }
        return best;
    }

    private void wander(Bot bot) {
        if (bot.distanceTo(wanderX, wanderZ) < 1.5 || bot.random.nextInt(200) == 0) {
            wanderX = bot.home.getX() + bot.random.nextDouble(-12, 12);
            wanderZ = bot.home.getZ() + bot.random.nextDouble(-12, 12);
        }
        bot.walkTo(wanderX, wanderZ, false);
    }

    private void spawnOne(Bot bot, RunContext run) {
        World world = bot.player.getWorld();
        double angle = bot.random.nextDouble(0, Math.PI * 2);
        double distance = bot.random.nextDouble(6, 10);
        int x = (int) Math.floor(bot.motor.x + Math.cos(angle) * distance);
        int z = (int) Math.floor(bot.motor.z + Math.sin(angle) * distance);
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return;
        }
        Location at = new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5);
        Husk husk = world.spawn(at, Husk.class, h -> h.setRemoveWhenFarAway(true));
        run.track(husk);
        spawned++;
    }
}
