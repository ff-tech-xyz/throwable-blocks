package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Slime bounces and wall taps, checked against the feel that was asked for. */
final class BounceTest {
    private static final double SLIME_SHARE = 0.8;
    private static final Throwables.Weight LIGHT = Throwables.Weight.LIGHT;
    private static final Throwables.Weight NORMAL = Throwables.Weight.NORMAL;
    private static final Throwables.Weight HEAVY = Throwables.Weight.HEAVY;

    // --- walls ---

    @Test
    void wallTapIsCappedAndGoesBackTheWayItCame() {
        for (double speed : new double[] {0.1, 0.5, 1.2, 3.0}) {
            for (double signed : new double[] {speed, -speed}) {
                double light = Bounce.wallBack(signed, Bounce.WALL_BOUNCE);
                double heavy = Bounce.wallBack(signed, Bounce.HEAVY_WALL_BOUNCE);
                assertTrue(Math.abs(light) <= 0.25 + 1e-9, "light " + light + " at " + signed);
                assertTrue(Math.abs(heavy) <= 0.0625 + 1e-9, "heavy " + heavy + " at " + signed);
                assertTrue(light * signed < 0, "light goes back, " + light + " at " + signed);
                assertTrue(heavy * signed < 0, "heavy goes back, " + heavy + " at " + signed);
            }
        }
        // A fifth of the speed until the cap.
        assertEquals(-0.02, Bounce.wallBack(0.1, Bounce.WALL_BOUNCE), 1e-9);
        assertEquals(0.1, Bounce.wallBack(-0.5, Bounce.WALL_BOUNCE), 1e-9);
        // A fast throw hits exactly the cap.
        assertEquals(-0.24, Bounce.wallBack(1.2, Bounce.WALL_BOUNCE), 1e-12);
        assertEquals(-0.25, Bounce.wallBack(1.5, Bounce.WALL_BOUNCE), 1e-12);
        assertEquals(0.25, Bounce.wallBack(-3.0, Bounce.WALL_BOUNCE), 1e-12);
        assertEquals(-1.0 / 16.0, Bounce.wallBack(1.2, Bounce.HEAVY_WALL_BOUNCE), 1e-12);
        assertEquals(1.0 / 16.0, Bounce.wallBack(-3.0, Bounce.HEAVY_WALL_BOUNCE), 1e-12);
    }

    @Test
    void tinyWallTapsAreNone() {
        assertEquals(0.0, Bounce.wallBack(0.02, Bounce.WALL_BOUNCE));
        assertEquals(0.0, Bounce.wallBack(-0.024, Bounce.HEAVY_WALL_BOUNCE));
        assertEquals(0.0, Bounce.wallBack(0.0, Bounce.WALL_BOUNCE));
        // An anvil's tap is below the full-bounce threshold but still happens.
        assertEquals(-0.03, Bounce.wallBack(0.15, Bounce.HEAVY_WALL_BOUNCE), 1e-12);
    }

    @Test
    void anOrdinaryWallHitIsATapWithoutKick() {
        Bounce.AxisHit hit = Bounce.axisHit(3.0, 0.0, LIGHT, true);
        assertEquals(-0.25, hit.speed(), 1e-12);
        assertTrue(hit.wallTap());
        assertFalse(hit.kicks());
        // A heavy block's share is always 0, even against a slime wall: a pixel's tap.
        Bounce.AxisHit anvilOnSlimeWall = Bounce.axisHit(0.4, 0.0, HEAVY, true);
        assertEquals(-0.0625, anvilOnSlimeWall.speed(), 1e-12);
        assertTrue(anvilOnSlimeWall.wallTap());
    }

    @Test
    void theWallTapCapShrinksWithWeight() {
        assertEquals(0.25, Bounce.wallCap(LIGHT), 1e-12);
        assertEquals(0.25, Bounce.wallCap(NORMAL), 1e-12);
        assertEquals(0.15625, Bounce.wallCap(new Throwables.Weight(2.25)), 1e-12);
        assertEquals(0.0625, Bounce.wallCap(HEAVY), 1e-12);
        // An anvil taps back exactly as before, through the weight.
        assertEquals(-1.0 / 16.0, Bounce.axisHit(1.2, 0.0, HEAVY, true).speed(), 1e-12);
        assertEquals(-0.25, Bounce.axisHit(1.5, 0.0, LIGHT, true).speed(), 1e-12);
        double previous = Double.POSITIVE_INFINITY;
        for (double w = 1.0; w <= 3.0; w += 0.05) {
            double cap = Bounce.wallCap(new Throwables.Weight(w));
            assertTrue(cap <= previous + 1e-12, "never grows with weight, at " + w);
            previous = cap;
        }
    }

    // --- full (slime) bounce ---

    @Test
    void onlySlimeGivesAFullBounce() {
        Bounce.AxisHit slime = Bounce.axisHit(-0.8, SLIME_SHARE, LIGHT, false);
        assertEquals(0.64, slime.speed(), 1e-9);
        assertTrue(slime.kicks());
        assertFalse(slime.wallTap());
        Bounce.AxisHit slimeWall = Bounce.axisHit(1.0, SLIME_SHARE, LIGHT, true);
        assertEquals(-0.8, slimeWall.speed(), 1e-9);
        assertFalse(slimeWall.wallTap(), "a slime wall is a full bounce, not a tap");
        // Sand on stone: ordinary, no bounce off the floor or ceiling.
        Bounce.AxisHit floor = Bounce.axisHit(-0.8, 0.0, LIGHT, false);
        assertEquals(0.0, floor.speed());
        assertFalse(floor.kicks());
        assertFalse(floor.wallTap());
        assertEquals(0.0, Bounce.axisHit(0.5, 0.0, LIGHT, false).speed(), "ceiling");
    }

    @Test
    void heavyNeverFullBounces() {
        Bounce.AxisHit anvilOnSlime = Bounce.axisHit(-0.8, SLIME_SHARE, HEAVY, false);
        assertEquals(0.0, anvilOnSlime.speed());
        assertFalse(anvilOnSlime.kicks());
    }

    @Test
    void fullBouncesKeepTheirShareAndSmallOnesStop() {
        assertEquals(0.8 * 0.8, Bounce.bounceBack(-0.8, 0.8), 1e-9);
        assertEquals(-0.8 * 0.8, Bounce.bounceBack(0.8, 0.8), 1e-9);
        // Gravity alone (0.04 a tick) must never make a resting block bounce, even on slime.
        assertEquals(0.0, Bounce.bounceBack(-0.04, 0.8));
        assertFalse(Bounce.axisHit(-0.04, 0.8, LIGHT, false).kicks());
    }
}
