package io.github.claniel.stresstest.move;

/**
 * The movement a game client would compute for a bot: walking, sprinting,
 * jumping, swimming and flying, with gravity and block collisions.
 *
 * <p>It uses the same numbers as the game (acceleration, friction, gravity,
 * jump speed) in a simpler form. The result is sent to the server as a normal
 * movement packet, and the server checks and applies it like for any player.
 * The motor only reads the world, it never changes it.
 */
public final class Motor {

    /** What the motor needs to know about the world. */
    public interface World {
        /** True if a box with these corners has no blocks in it. */
        boolean free(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);

        /** True if the chunk is loaded. The motor never walks into a chunk that is not. */
        boolean loaded(int chunkX, int chunkZ);
    }

    static final double HALF_WIDTH = 0.3;
    static final double HEIGHT = 1.8;

    public double x;
    public double y;
    public double z;
    public double vx;
    public double vy;
    public double vz;
    public boolean onGround;
    public boolean horizontalCollision;
    /** True when the last step was skipped because the next chunk is not loaded yet. */
    public boolean waitingForChunk;

    public void reset(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.vx = 0;
        this.vy = 0;
        this.vz = 0;
        this.horizontalCollision = false;
    }

    /** Knockback or another push from the server replaces the current velocity. */
    public void push(double vx, double vy, double vz) {
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.onGround = false;
    }

    /**
     * One tick of walking.
     *
     * @param yaw     Minecraft yaw in degrees: 0 is south (+z), 90 is west (-x)
     * @param forward -1 to 1
     * @param strafe  -1 to 1, positive is left
     */
    public void walk(World world, float yaw, double forward, double strafe, boolean jump, boolean sprint, boolean inWater) {
        double rad = Math.toRadians(yaw);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        double len = Math.hypot(forward, strafe);
        if (len > 1) {
            forward /= len;
            strafe /= len;
        }
        double dx = -sin * forward + cos * strafe;
        double dz = cos * forward + sin * strafe;
        boolean sprinting = sprint && forward > 0 && !inWater;
        double accel = inWater ? 0.02 : onGround ? (sprinting ? 0.13 : 0.1) : (sprinting ? 0.026 : 0.02);
        vx += dx * accel;
        vz += dz * accel;
        if (jump) {
            if (inWater) {
                vy += 0.04;
            } else if (onGround) {
                vy = 0.42;
                if (sprinting) {
                    vx += -sin * 0.2;
                    vz += cos * 0.2;
                }
            }
        }
        step(world);
        double drag = inWater ? 0.8 : onGround ? 0.546 : 0.91;
        vx *= drag;
        vz *= drag;
        vy = inWater ? vy * 0.8 - 0.02 : (vy - 0.08) * 0.98;
        if (Math.abs(vx) < 0.003) {
            vx = 0;
        }
        if (Math.abs(vz) < 0.003) {
            vz = 0;
        }
    }

    /** One tick of flying in a straight line, like creative flight or an elytra with rockets. */
    public void fly(World world, float yaw, float pitch, double blocksPerTick) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double horizontal = Math.cos(pitchRad) * blocksPerTick;
        vx = -Math.sin(yawRad) * horizontal;
        vz = Math.cos(yawRad) * horizontal;
        vy = -Math.sin(pitchRad) * blocksPerTick;
        step(world);
        onGround = false;
    }

    private void step(World world) {
        waitingForChunk = false;
        horizontalCollision = false;
        if (!world.loaded(floorChunk(x), floorChunk(z)) || !world.loaded(floorChunk(x + vx), floorChunk(z + vz))) {
            // A client shows "loading terrain" and waits. So does the bot.
            waitingForChunk = true;
            vx = 0;
            vz = 0;
            vy = 0;
            return;
        }
        if (vx != 0) {
            double d = fit(world, vx, 0, 0);
            if (d != vx) {
                horizontalCollision = true;
                vx = 0;
            }
            x += d;
        }
        if (vz != 0) {
            double d = fit(world, 0, 0, vz);
            if (d != vz) {
                horizontalCollision = true;
                vz = 0;
            }
            z += d;
        }
        if (vy != 0) {
            double d = fit(world, 0, vy, 0);
            if (d != vy) {
                onGround = vy < 0;
                vy = 0;
            } else {
                onGround = false;
            }
            y += d;
        }
    }

    /** How far the box can move along the delta before it touches a block. */
    private double fit(World world, double dx, double dy, double dz) {
        if (freeAt(world, dx, dy, dz)) {
            return dx + dy + dz;
        }
        double lo = 0;
        double hi = 1;
        for (int i = 0; i < 7; i++) {
            double mid = (lo + hi) / 2;
            if (freeAt(world, dx * mid, dy * mid, dz * mid)) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return (dx + dy + dz) * lo;
    }

    private boolean freeAt(World world, double dx, double dy, double dz) {
        double nx = x + dx;
        double ny = y + dy;
        double nz = z + dz;
        return world.free(nx - HALF_WIDTH, ny, nz - HALF_WIDTH, nx + HALF_WIDTH, ny + HEIGHT, nz + HALF_WIDTH);
    }

    private static int floorChunk(double coordinate) {
        return (int) Math.floor(coordinate) >> 4;
    }
}
