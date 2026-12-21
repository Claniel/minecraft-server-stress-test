package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.run.Bot;

/** Mostly standing still and looking around, with a step now and then, like an AFK player. */
final class Idle implements Behaviour {

    private long nextLook;
    private int stepTicks;

    @Override
    public void tick(Bot bot, RunContext run) {
        bot.stop();
        long now = run.tick();
        if (now >= nextLook) {
            bot.yaw += (float) bot.random.nextDouble(-100, 100);
            bot.pitch = (float) bot.random.nextDouble(-25, 35);
            nextLook = now + bot.random.nextInt(40, 200);
            if (bot.random.nextInt(5) == 0) {
                bot.player.swingMainHand();
            }
            if (bot.random.nextInt(8) == 0) {
                stepTicks = bot.random.nextInt(4, 12);
            }
        }
        if (stepTicks > 0) {
            stepTicks--;
            bot.forward = 1;
            bot.jump = bot.motor.horizontalCollision || bot.player.isInWater();
        } else if (bot.player.isInWater()) {
            bot.jump = true;
        }
    }
}
