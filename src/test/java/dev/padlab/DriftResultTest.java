package dev.padlab;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriftResultTest {

    private static OptionalInt suggested(double rest) {
        return new DriftResult(rest, 0, 0.08).suggestedLeft();
    }

    @Test
    void verdicts() {
        assertEquals(DriftResult.Verdict.NONE, new DriftResult(0.01, 0.029, 0.08).verdict());
        assertEquals(DriftResult.Verdict.HIDDEN_BY_DEADZONE, new DriftResult(0.05, 0.01, 0.08).verdict());
        assertEquals(DriftResult.Verdict.BEYOND_DEADZONE, new DriftResult(0.01, 0.10, 0.08).verdict());
    }

    @Test
    void suggestionIsTheDriftPlusAMarginRoundedUp() {
        assertEquals(OptionalInt.of(7), suggested(0.04));
        assertEquals(OptionalInt.of(8), suggested(0.041));
        assertEquals(OptionalInt.of(13), suggested(0.10));
    }

    @Test
    void aGoodStickStillGetsASmallDeadZone() {
        assertEquals(OptionalInt.of(5), suggested(0));
        assertEquals(OptionalInt.of(5), suggested(0.02));
        assertEquals(OptionalInt.of(6), suggested(0.021));
    }

    @Test
    void noSuggestionForAStickTooFarOff() {
        assertEquals(OptionalInt.of(25), suggested(0.22));
        assertEquals(OptionalInt.empty(), suggested(0.221));
        assertEquals(OptionalInt.empty(), suggested(1));
        assertEquals(OptionalInt.empty(), suggested(Math.sqrt(2)));
    }

    @Test
    void everySuggestionCoversTheDriftItCameFrom() {
        for (int i = 0; i <= 22_000; i++) {
            double rest = i / 100_000.0;
            assertTrue(suggested(rest).orElseThrow() / 100.0 >= rest + DriftResult.MARGIN - 1e-6, "at " + rest);
        }
    }

    @Test
    void sticksAreJudgedSeparately() {
        DriftResult d = new DriftResult(1, 0.04, 0.08);
        assertEquals(List.of("left"), d.tooFarOff());
        assertEquals(OptionalInt.of(7), d.suggestedRight());
        assertEquals("""
                Suggested dead zones for Test Pad
                Left stick: none, it rests too far off centre
                Right stick: 7% (2294 of 32767)
                """, d.suggestionText("Test Pad"));
        assertEquals(List.of(), new DriftResult(0.1, 0.2, 0.08).tooFarOff());
        assertEquals(List.of("left", "right"), new DriftResult(1, 1, 0.08).tooFarOff());
    }
}
