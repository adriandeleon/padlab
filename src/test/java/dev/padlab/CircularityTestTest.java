package dev.padlab;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CircularityTestTest {

    private static void rotate(CircularityTest t, java.util.function.DoubleUnaryOperator radiusAt) {
        for (int i = 0; i < 3600; i++) {
            double a = i * 2 * Math.PI / 3600;
            double r = radiusAt.applyAsDouble(a);
            t.add(Math.cos(a) * r, Math.sin(a) * r);
        }
    }

    @Test
    void perfectCircleHasNoError() {
        CircularityTest t = new CircularityTest();
        rotate(t, a -> 1.0);
        assertEquals(1.0, t.coverage(), 1e-9);
        assertEquals(0.0, t.averageError(), 1e-9);
        assertEquals(1.0, t.minReach(), 1e-9);
        assertEquals(1.0, t.maxReach(), 1e-9);
    }

    @Test
    void squareGateOvershootsInTheDiagonals() {
        CircularityTest t = new CircularityTest();
        // A square of half-width 1: radius 1 on the axes, √2 on the diagonals.
        rotate(t, a -> 1 / Math.max(Math.abs(Math.cos(a)), Math.abs(Math.sin(a))));
        assertEquals(1.0, t.minReach(), 0.01);
        assertEquals(Math.sqrt(2), t.maxReach(), 0.01);
        assertEquals(0.15, t.averageError(), 0.02);
    }

    @Test
    void shortStickReportsItsLowestReach() {
        CircularityTest t = new CircularityTest();
        rotate(t, a -> 0.9);
        assertEquals(0.9, t.minReach(), 1e-9);
        assertEquals(0.1, t.averageError(), 1e-9);
    }

    @Test
    void samplesNearTheCentreAreIgnored() {
        CircularityTest t = new CircularityTest();
        rotate(t, a -> 0.3);
        assertEquals(0.0, t.coverage());
        assertEquals(0.0, t.minReach());
    }

    @Test
    void partialRotationCoversPartOfTheCircle() {
        CircularityTest t = new CircularityTest();
        for (int i = 0; i < 900; i++) {          // a quarter turn
            double a = i * (Math.PI / 2) / 900;
            t.add(Math.cos(a), Math.sin(a));
        }
        assertEquals(0.25, t.coverage(), 1e-9);
    }

    @Test
    void slicesFollowScreenAngles() {
        assertEquals(0, CircularityTest.slice(1, 0.001));                    // right
        assertEquals(18, CircularityTest.slice(-0.001, 1));                  // down (y grows downwards)
        assertEquals(36, CircularityTest.slice(-1, -0.001));                 // left
        assertEquals(CircularityTest.DIRECTIONS - 1, CircularityTest.slice(1, -0.001));
    }
}
