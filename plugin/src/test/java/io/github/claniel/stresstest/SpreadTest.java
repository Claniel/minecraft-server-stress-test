package io.github.claniel.stresstest;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpreadTest {

    @Test
    void pointsStayOnTheDiscAndApart() {
        int n = 100;
        double radius = 200;
        double[][] points = new double[n][];
        for (int i = 0; i < n; i++) {
            points[i] = Spread.point(i, n, radius);
            assertTrue(Math.hypot(points[i][0], points[i][1]) <= radius + 1e-9);
        }
        double closest = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                closest = Math.min(closest, Math.hypot(points[i][0] - points[j][0], points[i][1] - points[j][1]));
            }
        }
        // Even spread: no two bots much closer than the average spacing.
        double spacing = radius * Math.sqrt(Math.PI / n);
        assertTrue(closest > spacing * 0.4, "closest " + closest);
    }

    @Test
    void zeroRadiusIsTheCenter() {
        assertArrayEquals(new double[] {0, 0}, Spread.point(3, 10, 0));
    }

    @Test
    void bearingsCoverTheCircle() {
        boolean[] quarter = new boolean[4];
        for (int i = 0; i < 8; i++) {
            float b = Spread.bearing(i);
            assertTrue(b >= 0 && b < 360);
            quarter[(int) (b / 90)] = true;
        }
        for (boolean q : quarter) {
            assertTrue(q);
        }
    }
}
