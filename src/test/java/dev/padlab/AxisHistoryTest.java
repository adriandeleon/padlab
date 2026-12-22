package dev.padlab;

import org.junit.jupiter.api.Test;

import static dev.padlab.GamepadState.LEFT_X;
import static dev.padlab.GamepadState.LEFT_Y;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AxisHistoryTest {

    private static final short FULL = 32767, HALF = 16384, NEG = -32768;

    @Test
    void emptyAxisIsNaN() {
        float[][] e = new AxisHistory(16).envelope(LEFT_X, 0, 100, 4);
        for (int c = 0; c < 4; c++) {
            assertTrue(Float.isNaN(e[0][c]));
            assertTrue(Float.isNaN(e[1][c]));
        }
    }

    @Test
    void valueHoldsUntilTheNextOne() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, 0, FULL);
        h.add(LEFT_X, 50, (short) 0);
        float[][] e = h.envelope(LEFT_X, 0, 100, 4);   // columns of 25
        assertEquals(1f, e[0][0], 1e-6);
        assertEquals(1f, e[0][1], 1e-6);
        // Column 2 starts at 50 with the change to 0
        assertEquals(0f, e[0][2], 1e-6);
        assertEquals(0f, e[1][3], 1e-6);
    }

    @Test
    void valueFromBeforeTheWindowCarriesIn() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, -500, HALF);
        float[][] e = h.envelope(LEFT_X, 0, 100, 2);
        assertEquals(HALF / 32767f, e[0][0], 1e-6);
        assertEquals(HALF / 32767f, e[1][1], 1e-6);
    }

    @Test
    void columnsBeforeTheFirstValueAreNaN() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, 60, FULL);
        float[][] e = h.envelope(LEFT_X, 0, 100, 4);
        assertTrue(Float.isNaN(e[0][0]));
        assertTrue(Float.isNaN(e[0][1]));
        assertEquals(1f, e[0][2], 1e-6);
    }

    @Test
    void shortSpikeIsKeptInItsColumn() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, 0, (short) 0);
        h.add(LEFT_X, 30, NEG);          // a 1-unit glitch inside column 1
        h.add(LEFT_X, 31, (short) 0);
        float[][] e = h.envelope(LEFT_X, 0, 100, 4);
        assertEquals(-1f, e[0][1], 1e-6);
        assertEquals(0f, e[1][1], 1e-6);
        assertEquals(0f, e[0][2], 1e-6);   // and gone after it
    }

    @Test
    void axesAreIndependent() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, 0, FULL);
        assertTrue(h.isEmpty(LEFT_Y));
        assertTrue(Float.isNaN(h.envelope(LEFT_Y, 0, 10, 1)[0][0]));
    }

    @Test
    void oldValuesAreDroppedWhenFull() {
        AxisHistory h = new AxisHistory(4);
        for (int t = 0; t < 10; t++) h.add(LEFT_X, t * 10, (short) (t * 1000));
        // Kept: times 60..90. Before 60 there is no value left, from 60 on there is.
        float[][] e = h.envelope(LEFT_X, 0, 100, 10);
        assertTrue(Float.isNaN(e[0][5]));
        assertEquals(6000 / 32767f, e[0][6], 1e-6);
        // A column includes the value carried into it, so steps draw as continuous lines
        assertEquals(8000 / 32767f, e[0][9], 1e-6);
        assertEquals(9000 / 32767f, e[1][9], 1e-6);
    }

    @Test
    void olderValuesThanTheNewestAreIgnored() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, 50, FULL);
        h.add(LEFT_X, 40, (short) 0);
        float[][] e = h.envelope(LEFT_X, 0, 100, 2);
        assertEquals(1f, e[0][1], 1e-6);
        assertEquals(1f, e[1][1], 1e-6);
    }

    @Test
    void valueAtIsTheLastValueAtOrBefore() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, 10, FULL);
        h.add(LEFT_X, 20, (short) 0);
        assertTrue(Float.isNaN(h.valueAt(LEFT_X, 5)));
        assertEquals(1f, h.valueAt(LEFT_X, 10), 1e-6);
        assertEquals(1f, h.valueAt(LEFT_X, 19), 1e-6);
        assertEquals(0f, h.valueAt(LEFT_X, 20), 1e-6);
        assertEquals(0f, h.valueAt(LEFT_X, 1000), 1e-6);
    }

    @Test
    void copyIsIndependent() {
        AxisHistory h = new AxisHistory(16);
        h.add(LEFT_X, 0, FULL);
        AxisHistory c = h.copy();
        h.add(LEFT_X, 50, (short) 0);
        assertEquals(1f, c.envelope(LEFT_X, 0, 100, 1)[0][0], 1e-6);
        assertEquals(0f, h.envelope(LEFT_X, 0, 100, 1)[0][0], 1e-6);
    }
}
