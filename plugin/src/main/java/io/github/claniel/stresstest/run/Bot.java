package io.github.claniel.stresstest.run;

import io.github.claniel.stresstest.Profile;
import io.github.claniel.stresstest.behave.Behaviour;
import io.github.claniel.stresstest.move.Motor;
import java.util.SplittableRandom;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** One bot: who it is, what it does, and the input it gives this tick. */
public final class Bot {

    public final int index;
    public final String name;
    public final UUID id;
    public final Profile profile;
    public final SplittableRandom random;
    public final Motor motor = new Motor();

    public Player player;
    public Location home;
    public Behaviour behaviour;

    // Input for this tick, set by the behaviour.
    public float yaw;
    public float pitch;
    public double forward;
    public double strafe;
    public boolean jump;
    public boolean sprint;
    public boolean flying;
    public double flySpeed;

    // State the run keeps.
    public boolean online;
    public boolean left;
    public String leftReason;
    public int deaths;
    int deadTicks;
    boolean sendHome;
    float lastYaw;
    float lastPitch;
    double lastX;
    double lastY;
    double lastZ;
    int ticksSinceMovePacket;
    long nextChat;
    long lastPackets;

    // Numbers for the report.
    public double moved;
    public long waitTicks;
    public long activeTicks;

    Bot(int index, String name, UUID id, Profile profile, long seed) {
        this.index = index;
        this.name = name;
        this.id = id;
        this.profile = profile;
        this.random = new SplittableRandom(seed);
    }

    /** Stand still this tick. */
    public void stop() {
        forward = 0;
        strafe = 0;
        jump = false;
        sprint = false;
    }

    /** Turn towards a point and walk to it. Jumps over single blocks and swims up in water. */
    public void walkTo(double x, double z, boolean sprinting) {
        double dx = x - motor.x;
        double dz = z - motor.z;
        if (dx * dx + dz * dz > 0.01) {
            yaw = yawTowards(dx, dz);
        }
        pitch = 0;
        forward = 1;
        strafe = 0;
        sprint = sprinting;
        jump = motor.horizontalCollision || (player != null && player.isInWater());
    }

    /** Look at a point. */
    public void lookAt(double x, double y, double z) {
        double dx = x - motor.x;
        double dy = y - (motor.y + 1.62);
        double dz = z - motor.z;
        yaw = yawTowards(dx, dz);
        pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
    }

    public double distanceTo(double x, double z) {
        return Math.hypot(x - motor.x, z - motor.z);
    }

    public double distanceFromHome() {
        return home == null ? 0 : distanceTo(home.getX(), home.getZ());
    }

    /** Minecraft yaw for a direction: 0 is south (+z), 90 is west (-x). */
    public static float yawTowards(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }
}
