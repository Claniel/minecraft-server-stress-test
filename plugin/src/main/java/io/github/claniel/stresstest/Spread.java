package io.github.claniel.stresstest;

/** Spawn points spread evenly over a disc, on a sunflower spiral. */
public final class Spread {

    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));

    private Spread() {
    }

    /** Point {@code i} of {@code n} on a disc with this radius, as {x, z} offsets from the center. */
    public static double[] point(int i, int n, double radius) {
        if (n <= 0 || i < 0 || i >= n) {
            throw new IllegalArgumentException("point " + i + " of " + n);
        }
        if (radius <= 0) {
            return new double[] {0, 0};
        }
        double r = radius * Math.sqrt((i + 0.5) / n);
        double a = i * GOLDEN_ANGLE;
        return new double[] {r * Math.cos(a), r * Math.sin(a)};
    }

    /** A direction for bot {@code i}, spread over the whole circle, in degrees of Minecraft yaw. */
    public static float bearing(int i) {
        return (float) Math.toDegrees((i * GOLDEN_ANGLE) % (2 * Math.PI));
    }
}
