package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The slide and bounce maths, checked against the feel that was asked for. */
final class SettleTest {
    /** Vanilla slipperiness: most blocks 0.6, ice and packed ice 0.98, blue ice 0.989. */
    private static final double STONE = 0.6;
    private static final double ICE = 0.98;
    /** Vanilla air drag, applied every tick on top of ground grip. */
    private static final double AIR_DRAG = 0.98;
    /** Roughly how fast a sand block is still moving sideways when a flat throw lands. */
    private static final double LANDING_SPEED = 0.95;

    private static final Throwables.Weight LIGHT = Throwables.Weight.LIGHT;
    private static final Throwables.Weight HEAVY = Throwables.Weight.HEAVY;

    @Test
    void sandSlidesAboutOneBlockOnStone() {
        double distance = slide(LANDING_SPEED, Settle.grip(STONE, LIGHT));
        assertTrue(distance > 0.7 && distance < 1.5, "slid " + distance);
    }

    @Test
    void iceMakesItSlideMuchFurther() {
        double onStone = slide(LANDING_SPEED, Settle.grip(STONE, LIGHT));
        double onIce = slide(LANDING_SPEED, Settle.grip(ICE, LIGHT));
        assertTrue(onIce > onStone * 4, "ice " + onIce + " vs stone " + onStone);
    }

    @Test
    void heavyBlocksGripHarder() {
        assertTrue(Settle.grip(STONE, HEAVY) < Settle.grip(STONE, Throwables.Weight.NORMAL));
        assertTrue(Settle.grip(STONE, Throwables.Weight.NORMAL) < Settle.grip(STONE, LIGHT));
        // A heavy block barely slides on stone but still moves on ice.
        assertTrue(slide(0.4, Settle.grip(STONE, HEAVY)) < 0.2);
        assertTrue(slide(0.4, Settle.grip(ICE, HEAVY)) > 0.8);
    }

    @Test
    void bouncesKeepTheirShareAndSmallOnesStop() {
        assertEquals(0.15 * 0.8, Settle.bounceBack(-0.8, 0.15), 1e-9);
        assertEquals(0.8 * 0.8, Settle.bounceBack(-0.8, 0.8), 1e-9);
        assertEquals(-0.15 * 0.8, Settle.bounceBack(0.8, 0.15), 1e-9);
        // Gravity alone (0.04 a tick) must never make a resting block bounce, even on slime.
        assertEquals(0.0, Settle.bounceBack(-0.04, 0.8));
        assertEquals(0.0, Settle.bounceBack(-0.04, 0.95));
    }

    @Test
    void heavyNeverBouncesAndSlimeBouncesOffStone() {
        assertEquals(0.0, Settle.bounceShare(true, 0.8, 0.0));
        assertEquals(0.0, Settle.bounceShare(true, 0.15, 0.8));
        // A thrown slime block on stone keeps slime's share; sand on slime too; sand on stone the small one.
        assertEquals(0.8, Settle.bounceShare(false, 0.15, 0.8));
        assertEquals(0.8, Settle.bounceShare(false, 0.8, 0.0));
        assertEquals(0.15, Settle.bounceShare(false, 0.15, 0.0));
    }

    @Test
    void timeoutStopsHoldingAfterTheFlightLimit() {
        assertEquals(300, Settle.FLIGHT_LIMIT);
        assertEquals(100, Settle.heldTime(50, 140));
        assertEquals(37, Settle.heldTime(37, 37));
        assertEquals(100, Settle.heldTime(Settle.FLIGHT_LIMIT - 1, 299));
        assertTrue(Settle.heldTime(Settle.FLIGHT_LIMIT, 100) > 600, "vanilla must drop it");
        assertTrue(Settle.heldTime(Settle.FLIGHT_LIMIT + 50, 100) > 600);
    }

    /** Total distance covered when the speed is multiplied by grip and air drag every tick. */
    private static double slide(double speed, double grip) {
        double distance = 0;
        for (int tick = 0; tick < 1000 && speed > 0.001; tick++) {
            speed *= grip * AIR_DRAG;
            distance += speed;
        }
        return distance;
    }
}
