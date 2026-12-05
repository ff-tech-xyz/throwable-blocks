package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ThrowerTest {
    @Test
    void withSneakToThrowOffEveryRightClickThrows() {
        assertTrue(Thrower.mayThrow(false, false));
        assertTrue(Thrower.mayThrow(false, true));
    }

    @Test
    void withSneakToThrowOnOnlySneakingThrows() {
        assertFalse(Thrower.mayThrow(true, false));
        assertTrue(Thrower.mayThrow(true, true));
    }
}
