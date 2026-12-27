package dev.padlab;

import org.junit.jupiter.api.Test;

import static dev.padlab.JoystickState.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RawActivityTest {

    private static JoystickState state(short[] axes, RawActivity a, boolean[] buttons, byte[] hats) {
        return new JoystickState(1, false, "Stick", 4, 0x044f, 0x0402, axes, a.min(), a.max(),
                buttons, a.pressed(), hats, a.directions(), null, false);
    }

    @Test
    void rangeStartsWhereTheAxisRests() {
        // A trigger or throttle often rests at one end, not at 0
        RawActivity a = new RawActivity(new short[]{-32768, 0}, 0, 0);
        assertArrayEquals(new short[]{-32768, 0}, a.min());
        assertArrayEquals(new short[]{-32768, 0}, a.max());
        a.axis(0, (short) 1200);
        a.axis(0, (short) -400);
        assertArrayEquals(new short[]{-32768, 0}, a.min());
        assertArrayEquals(new short[]{1200, 0}, a.max());
    }

    @Test
    void movedOnlyOnceTheAxisLeavesItsStart() {
        RawActivity a = new RawActivity(new short[]{-32768, 5}, 0, 0);
        a.axis(1, (short) 5);
        JoystickState before = state(new short[]{-32768, 5}, a, new boolean[0], new byte[0]);
        assertFalse(before.moved(0));
        assertFalse(before.moved(1));
        a.axis(1, (short) 6);
        assertTrue(state(new short[]{-32768, 6}, a, new boolean[0], new byte[0]).moved(1));
        assertFalse(before.moved(1), "an earlier snapshot must not change");
    }

    @Test
    void buttonsAndHatDirectionsAreRemembered() {
        RawActivity a = new RawActivity(new short[0], 3, 2);
        a.button(1);
        a.hat(0, (byte) (UP | RIGHT));      // a diagonal counts for both
        a.hat(0, (byte) 0);
        a.hat(0, (byte) LEFT);
        assertArrayEquals(new boolean[]{false, true, false}, a.pressed());
        assertArrayEquals(new byte[]{UP | RIGHT | LEFT, 0}, a.directions());
    }

    @Test
    void resetStartsFromTheCurrentPosition() {
        RawActivity a = new RawActivity(new short[]{0}, 2, 1);
        a.axis(0, (short) 32767);
        a.axis(0, (short) -32768);
        a.button(0);
        a.hat(0, (byte) DOWN);
        a.reset(new short[]{250}, new boolean[]{false, true}, new byte[]{LEFT});
        assertArrayEquals(new short[]{250}, a.min());
        assertArrayEquals(new short[]{250}, a.max());
        assertArrayEquals(new boolean[]{false, true}, a.pressed());
        assertArrayEquals(new byte[]{LEFT}, a.directions());
    }

    @Test
    void inputsTheDeviceNeverAnnouncedAreIgnored() {
        RawActivity a = new RawActivity(new short[1], 1, 1);
        a.axis(1, (short) 5);
        a.button(200);
        a.hat(1, (byte) UP);
        assertArrayEquals(new boolean[]{false}, a.pressed());
        assertArrayEquals(new byte[]{0}, a.directions());
    }

    @Test
    void describesTheDevice() {
        JoystickState s = state(new short[4], new RawActivity(new short[4], 1, 0), new boolean[1], new byte[0]);
        assertEquals("4 axes, 1 button, no hats", s.inputs());
        assertEquals("flight stick", s.typeName());
        assertEquals("044f:0402", s.vidPid());
        assertEquals(-1, scaled((short) -32768));
        assertEquals(1, scaled((short) 32767));
    }
}
