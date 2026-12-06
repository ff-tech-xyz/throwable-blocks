package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Thrown TNT's fuse: held in flight with the fuse disabled, vanilla's countdown otherwise. */
final class FlightTest {
    private static final int START = Thrower.TNT_FUSE_TICKS;

    @Test
    void theFuseIsVanillasFourSeconds() {
        assertEquals(80, START);
    }

    @Test
    void aHeldFuseStaysAtItsStartWhileItFlies() {
        assertEquals(START, fuseAfter(Thrower.TntMode.HELD_FUSE_IMPACT, Settle.FLIGHT_LIMIT - 1));
        for (int fuse = START; fuse > 0; fuse--) {
            assertEquals(START, Flight.heldFuse(Thrower.TntMode.HELD_FUSE_IMPACT, fuse));
        }
    }

    @Test
    void anImpactIsNeverHeldBack() {
        assertEquals(0, Flight.heldFuse(Thrower.TntMode.HELD_FUSE_IMPACT, 0));
    }

    @Test
    void withAFuseItCountsDownAndRunsOut() {
        for (Thrower.TntMode mode : new Thrower.TntMode[] {Thrower.TntMode.FUSE_AND_IMPACT, Thrower.TntMode.FUSE_ONLY}) {
            assertEquals(START - 10, fuseAfter(mode, 10), mode.name());
            assertEquals(0, fuseAfter(mode, START), mode.name());
            for (int fuse = START; fuse >= 0; fuse--) {
                assertEquals(fuse, Flight.heldFuse(mode, fuse), mode.name());
            }
        }
    }

    @Test
    void heldTntThatTouchesNothingDropsAsAnItemAtTheFlightLimit() {
        assertFalse(Flight.dropsAsItem(Thrower.TntMode.HELD_FUSE_IMPACT, 0));
        assertFalse(Flight.dropsAsItem(Thrower.TntMode.HELD_FUSE_IMPACT, Settle.FLIGHT_LIMIT - 1));
        assertTrue(Flight.dropsAsItem(Thrower.TntMode.HELD_FUSE_IMPACT, Settle.FLIGHT_LIMIT));
        assertTrue(Flight.dropsAsItem(Thrower.TntMode.HELD_FUSE_IMPACT, Settle.FLIGHT_LIMIT + 20));
        // With a fuse it has exploded long before; it never turns into an item.
        for (Thrower.TntMode mode : new Thrower.TntMode[] {Thrower.TntMode.FUSE_AND_IMPACT, Thrower.TntMode.FUSE_ONLY}) {
            assertFalse(Flight.dropsAsItem(mode, Settle.FLIGHT_LIMIT), mode.name());
        }
    }

    /** The fuse after {@code ticks} ticks in the air: the hold at the start of each tick, then vanilla's -1. */
    private static int fuseAfter(Thrower.TntMode mode, int ticks) {
        int fuse = START;
        for (int tick = 0; tick < ticks; tick++) {
            fuse = Flight.heldFuse(mode, fuse) - 1;
        }
        return Flight.heldFuse(mode, fuse);
    }
}
