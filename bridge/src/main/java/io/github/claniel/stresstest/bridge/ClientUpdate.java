package io.github.claniel.stresstest.bridge;

/**
 * What happened to a bot's connection since the last tick.
 *
 * @param teleported   the server moved the bot (teleport, respawn or a rejected move)
 * @param knockback    the server pushed the bot, the velocity is in vx, vy, vz
 * @param disconnected the server or another plugin closed the connection
 */
public record ClientUpdate(boolean teleported, boolean knockback, double vx, double vy, double vz, boolean disconnected) {

    public static final ClientUpdate NOTHING = new ClientUpdate(false, false, 0, 0, 0, false);
}
