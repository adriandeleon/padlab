package dev.padlab;

import org.junit.jupiter.api.Test;

import static dev.padlab.MappingRecorder.Phase.*;
import static dev.padlab.MappingTarget.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MappingRecorderTest {

    private static final long FRAME = 16_000_000L;

    // A device with two stick axes, a trigger that rests at its low end, one that rests at its high end,
    // and one that rests in the middle; 8 buttons and a hat
    private final short[] axes = {300, -200, -32768, 32767, 0};
    private final boolean[] buttons = new boolean[8];
    private final byte[] hats = new byte[1];
    private long now;
    private MappingRecorder rec = new MappingRecorder(state());

    private JoystickState state() {
        return new JoystickState(1, false, "Pad", 0, 1, 2, axes.clone(), axes.clone(), axes.clone(),
                buttons.clone(), buttons.clone(), hats.clone(), hats.clone(), null, false);
    }

    private void frames(int n) {
        for (int i = 0; i < n; i++) rec.update(state(), now += FRAME);
    }

    private void press(int button) {
        buttons[button] = true;
        frames(3);
        buttons[button] = false;
        frames(12);
    }

    /** Moves an axis to a value and back, a step per frame like a finger would. */
    private void sweep(int axis, int to) {
        short rest = axes[axis];
        for (int i = 1; i <= 8; i++) {
            axes[axis] = (short) (rest + (to - rest) * i / 8);
            frames(1);
        }
        for (int i = 7; i >= 0; i--) {
            axes[axis] = (short) (rest + (to - rest) * i / 8);
            frames(1);
        }
        frames(12);
    }

    private void goTo(MappingTarget t) {
        while (rec.current() != t) rec.skip();
    }

    private String mapped(MappingTarget t) {
        Binding b = rec.bindings().get(t);
        return b == null ? null : b.sdl();
    }

    @Test
    void mapsAButtonOnceItIsReleased() {
        buttons[3] = true;
        frames(30);
        assertEquals(HELD, rec.phase());
        assertNull(mapped(SOUTH));
        buttons[3] = false;
        frames(12);
        assertEquals("b3", mapped(SOUTH));
        assertEquals(EAST, rec.current());
        assertEquals(WAITING, rec.phase());
    }

    @Test
    void aBouncingButtonMapsOnlyOneControl() {
        for (int i = 0; i < 4; i++) {
            buttons[3] = !buttons[3];
            frames(2);
        }
        assertEquals(SOUTH, rec.current());
        frames(12);
        assertEquals(EAST, rec.current());
        assertNull(mapped(EAST));
    }

    @Test
    void mapsHatDirections() {
        goTo(DPAD_UP);
        hats[0] = JoystickState.UP;
        frames(3);
        hats[0] = 0;
        frames(12);
        // Rolling over a diagonal still counts as the direction that came first
        hats[0] = JoystickState.DOWN;
        frames(2);
        hats[0] = JoystickState.DOWN | JoystickState.LEFT;
        frames(2);
        hats[0] = 0;
        frames(12);
        assertEquals("h0.1", mapped(DPAD_UP));
        assertEquals("h0.4", mapped(DPAD_DOWN));
        hats[0] = JoystickState.UP | JoystickState.LEFT;
        frames(3);
        hats[0] = 0;
        frames(12);
        assertEquals(DPAD_LEFT, rec.current());
        assertTrue(rec.problem().contains("diagonal"));
    }

    @Test
    void mapsADpadThatIsTwoAxes() {
        goTo(DPAD_UP);
        sweep(1, -32768);
        sweep(1, 32767);
        assertEquals("-a1", mapped(DPAD_UP));
        assertEquals("+a1", mapped(DPAD_DOWN));
    }

    @Test
    void tellsATriggersRestFromItsAxis() {
        goTo(LEFT_TRIGGER);
        sweep(2, 32767);
        assertEquals("a2", mapped(LEFT_TRIGGER));
        sweep(3, -32768);
        assertEquals("a3~", mapped(RIGHT_TRIGGER));
        rec.redo(RIGHT_TRIGGER);
        frames(12);
        sweep(4, 32767);
        assertEquals("+a4", mapped(RIGHT_TRIGGER));
        assertEquals(DONE, rec.phase());
    }

    @Test
    void bothTriggersCanShareAnAxis() {
        goTo(LEFT_TRIGGER);
        sweep(4, 32767);
        sweep(4, -32768);
        assertEquals("+a4", mapped(LEFT_TRIGGER));
        assertEquals("-a4", mapped(RIGHT_TRIGGER));
    }

    @Test
    void aTriggerThatIsAlsoAButtonUsesTheAxis() {
        goTo(LEFT_TRIGGER);
        buttons[6] = true;
        frames(1);
        sweep(2, 32767);
        buttons[6] = false;
        frames(60);
        assertEquals("a2", mapped(LEFT_TRIGGER));
        press(7);       // and one with only a button uses that
        assertEquals("b7", mapped(RIGHT_TRIGGER));
    }

    @Test
    void aTriggerHeldHalfwayWhileReleasingStillCountsAsWhole() {
        goTo(LEFT_TRIGGER);
        axes[2] = 32767;
        frames(3);
        axes[2] = -8000;
        frames(20);
        assertEquals(HELD, rec.phase());
        axes[2] = -32768;
        frames(12);
        assertEquals("a2", mapped(LEFT_TRIGGER));
    }

    @Test
    void mapsSticksAndTheirDirection() {
        goTo(LEFT_X);
        sweep(0, 32767);
        sweep(1, -32768);       // pulled down, but this device's axis goes up
        assertEquals("a0", mapped(LEFT_X));
        assertEquals("a1~", mapped(LEFT_Y));
    }

    @Test
    void aStickPushedDiagonallyUsesItsFreeAxis() {
        goTo(LEFT_X);
        sweep(0, 32767);
        axes[0] = 31000;
        axes[1] = 25000;
        frames(3);
        axes[0] = 300;
        axes[1] = -200;
        frames(12);
        assertEquals("a1", mapped(LEFT_Y));
    }

    @Test
    void refusesAButtonForAStick() {
        goTo(LEFT_X);
        press(1);
        assertEquals(LEFT_X, rec.current());
        assertTrue(rec.problem().contains("button"));
    }

    @Test
    void refusesAnInputThatIsAlreadyUsed() {
        press(3);
        press(3);
        assertEquals(EAST, rec.current());
        assertEquals("Button 3 is already used for A. Use a different one, or skip this.", rec.problem());
        press(4);
        assertEquals("b4", mapped(EAST));
        assertEquals("", rec.problem());
    }

    @Test
    void goingBackAsksAgainAndCanKeepTheSameInput() {
        press(3);
        rec.back();
        assertEquals(SOUTH, rec.current());
        press(3);
        assertEquals("b3", mapped(SOUTH));
        assertEquals(EAST, rec.current());
    }

    @Test
    void skippingWhileHoldingDoesNotMapTheNextControl() {
        buttons[3] = true;
        frames(3);
        rec.skip();
        assertEquals(SETTLING, rec.phase());
        frames(30);
        assertEquals(SETTLING, rec.phase());
        buttons[3] = false;
        frames(12);
        assertEquals(WAITING, rec.phase());
        assertEquals(EAST, rec.current());
        assertTrue(rec.bindings().isEmpty());
    }

    @Test
    void aSwitchThatIsOnFromTheStartIsIgnoredUntilItIsTurnedOff() {
        buttons[5] = true;
        rec = new MappingRecorder(state());
        press(3);
        assertEquals("b3", mapped(SOUTH));
        buttons[5] = false;
        frames(12);
        assertEquals(EAST, rec.current());
        press(5);
        assertEquals("b5", mapped(EAST));
    }

    @Test
    void redoingOneControlKeepsTheOthers() {
        press(3);
        press(4);
        rec.finish();
        assertEquals(DONE, rec.phase());
        rec.redo(SOUTH);
        frames(12);
        press(6);
        assertEquals(DONE, rec.phase());
        assertEquals("b6", mapped(SOUTH));
        assertEquals("b4", mapped(EAST));
    }

    @Test
    void startsFromAKnownMapping() {
        rec = new MappingRecorder(state(), java.util.Map.of(SOUTH, Binding.button(0), EAST, Binding.button(1)));
        assertEquals(DONE, rec.phase());
        rec.redo(EAST);
        frames(12);
        press(2);
        assertEquals("b0", mapped(SOUTH));
        assertEquals("b2", mapped(EAST));
        assertEquals(DONE, rec.phase());
        rec.restart();
        frames(12);
        assertEquals(SOUTH, rec.current());
        assertTrue(rec.bindings().isEmpty());
    }

    @Test
    void doesNotAskForSticksWithoutAxes() {
        JoystickState s = new JoystickState(1, false, "Arcade", 0, 1, 2, new short[0], new short[0], new short[0],
                buttons, buttons, hats, hats, null, false);
        assertFalse(new MappingRecorder(s).targets().contains(LEFT_X));
        assertTrue(rec.targets().contains(LEFT_X));
        assertEquals(MappingTarget.values().length, rec.targets().size());
    }
}
