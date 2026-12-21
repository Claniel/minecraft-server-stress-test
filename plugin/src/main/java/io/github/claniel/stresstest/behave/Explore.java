package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.Spread;
import io.github.claniel.stresstest.run.Bot;

/**
 * Walks and sprints outwards in its own direction, so the server loads and
 * generates new chunks, like players exploring a fresh world. Turns back at
 * the configured distance from the test center.
 */
final class Explore implements Behaviour {

    private float bearing;
    private double targetX;
    private double targetZ;
    private boolean sprinting;
    private long checkAt;
    private double checkX;
    private double checkZ;

    @Override
    public void start(Bot bot, RunContext run) {
        bearing = Spread.bearing(bot.index);
        pickTarget(bot, run);
        checkAt = run.tick() + 60;
        checkX = bot.motor.x;
        checkZ = bot.motor.z;
    }

    @Override
    public void tick(Bot bot, RunContext run) {
        if (bot.distanceTo(targetX, targetZ) < 2) {
            pickTarget(bot, run);
        }
        long now = run.tick();
        if (now >= checkAt) {
            // Stuck behind a wall or in a hole: turn and try another way.
            if (Math.hypot(bot.motor.x - checkX, bot.motor.z - checkZ) < 1.5 && !bot.motor.waitingForChunk) {
                bearing += (float) bot.random.nextDouble(90, 270);
                pickTarget(bot, run);
            }
            checkAt = now + 60;
            checkX = bot.motor.x;
            checkZ = bot.motor.z;
        }
        bot.walkTo(targetX, targetZ, sprinting);
    }

    private void pickTarget(Bot bot, RunContext run) {
        if (bot.distanceFromHome() > run.settings().exploreMaxDistance()) {
            bearing = Bot.yawTowards(bot.home.getX() - bot.motor.x, bot.home.getZ() - bot.motor.z)
                    + (float) bot.random.nextDouble(-20, 20);
        } else {
            bearing += (float) bot.random.nextDouble(-35, 35);
        }
        double step = bot.random.nextDouble(24, 64);
        double rad = Math.toRadians(bearing);
        targetX = bot.motor.x - Math.sin(rad) * step;
        targetZ = bot.motor.z + Math.cos(rad) * step;
        sprinting = bot.random.nextDouble() < run.settings().sprintChance();
    }
}
