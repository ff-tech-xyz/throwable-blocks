package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bounce, wall, slide and place rules, checked against the feel that was asked for. */
final class SettleTest {
    /** Vanilla friction: most blocks 0.6, slime 0.8, ice and packed ice 0.98, blue ice 0.989. */
    private static final double STONE = 0.6;
    private static final double SLIME = 0.8;
    private static final double ICE = 0.98;
    private static final double BLUE_ICE = 0.989;
    /** Roughly how fast a sand block is still moving sideways when a flat throw lands. */
    private static final double LANDING_SPEED = 0.95;
    private static final double SLIME_SHARE = 0.8;

    private static final Throwables.Weight LIGHT = Throwables.Weight.LIGHT;
    private static final Throwables.Weight NORMAL = Throwables.Weight.NORMAL;
    private static final Throwables.Weight HEAVY = Throwables.Weight.HEAVY;

    // --- walls ---

    @Test
    void wallTapIsCappedAndGoesBackTheWayItCame() {
        for (double speed : new double[] {0.1, 0.5, 1.2, 3.0}) {
            for (double signed : new double[] {speed, -speed}) {
                double light = Settle.wallBack(signed, false);
                double heavy = Settle.wallBack(signed, true);
                assertTrue(Math.abs(light) <= 0.25 + 1e-9, "light " + light + " at " + signed);
                assertTrue(Math.abs(heavy) <= 0.0625 + 1e-9, "heavy " + heavy + " at " + signed);
                assertTrue(light * signed < 0, "light goes back, " + light + " at " + signed);
                assertTrue(heavy * signed < 0, "heavy goes back, " + heavy + " at " + signed);
            }
        }
        // A fifth of the speed until the cap.
        assertEquals(-0.02, Settle.wallBack(0.1, false), 1e-9);
        assertEquals(0.1, Settle.wallBack(-0.5, false), 1e-9);
        // A fast throw hits exactly the cap.
        assertEquals(-0.24, Settle.wallBack(1.2, false), 1e-12);
        assertEquals(-0.25, Settle.wallBack(1.5, false), 1e-12);
        assertEquals(0.25, Settle.wallBack(-3.0, false), 1e-12);
        assertEquals(-1.0 / 16.0, Settle.wallBack(1.2, true), 1e-12);
        assertEquals(1.0 / 16.0, Settle.wallBack(-3.0, true), 1e-12);
    }

    @Test
    void tinyWallTapsAreNone() {
        assertEquals(0.0, Settle.wallBack(0.02, false));
        assertEquals(0.0, Settle.wallBack(-0.024, true));
        assertEquals(0.0, Settle.wallBack(0.0, false));
        // An anvil's tap is below the full-bounce threshold but still happens.
        assertEquals(-0.03, Settle.wallBack(0.15, true), 1e-12);
    }

    @Test
    void anOrdinaryWallHitIsATapWithoutKick() {
        Settle.AxisHit hit = Settle.axisHit(3.0, Settle.bounceShare(false, 0.0, 0.0), false, true);
        assertEquals(-0.25, hit.speed(), 1e-12);
        assertTrue(hit.wallTap());
        assertFalse(hit.kicks());
        Settle.AxisHit anvilOnSlimeWall = Settle.axisHit(0.4, Settle.bounceShare(true, SLIME_SHARE, 0.0), true, true);
        assertEquals(-0.0625, anvilOnSlimeWall.speed(), 1e-12);
        assertTrue(anvilOnSlimeWall.wallTap());
    }

    @Test
    void sidewaysSpeedIsDroppedTheTickAfterAWallTap() {
        Settle.WallStep tap = Settle.wallStep(false, true);
        assertFalse(tap.zeroNow(), "the tap tick moves it back");
        assertTrue(tap.zeroNext());
        Settle.WallStep next = Settle.wallStep(tap.zeroNext(), false);
        assertTrue(next.zeroNow(), "then straight down");
        assertFalse(next.zeroNext(), "and the flag is cleared");
        Settle.WallStep after = Settle.wallStep(next.zeroNext(), false);
        assertFalse(after.zeroNow());
        assertFalse(after.zeroNext());
        // Tapping again on the zero tick starts over: one tick back, then zero.
        Settle.WallStep again = Settle.wallStep(true, true);
        assertFalse(again.zeroNow());
        assertTrue(again.zeroNext());
    }

    // --- full (slime) bounce ---

    @Test
    void onlySlimeGivesAFullBounce() {
        // A thrown slime block on stone, and sand hitting a slime face: slime's share.
        assertEquals(SLIME_SHARE, Settle.bounceShare(false, 0.0, SLIME_SHARE));
        assertEquals(SLIME_SHARE, Settle.bounceShare(false, SLIME_SHARE, 0.0));
        Settle.AxisHit slime = Settle.axisHit(-0.8, Settle.bounceShare(false, 0.0, SLIME_SHARE), false, false);
        assertEquals(0.64, slime.speed(), 1e-9);
        assertTrue(slime.kicks());
        assertFalse(slime.wallTap());
        Settle.AxisHit slimeWall = Settle.axisHit(1.0, SLIME_SHARE, false, true);
        assertEquals(-0.8, slimeWall.speed(), 1e-9);
        assertFalse(slimeWall.wallTap(), "a slime wall is a full bounce, not a tap");
        // Sand on stone: ordinary, no bounce off the floor or ceiling.
        assertEquals(0.0, Settle.bounceShare(false, 0.0, 0.0));
        Settle.AxisHit floor = Settle.axisHit(-0.8, 0.0, false, false);
        assertEquals(0.0, floor.speed());
        assertFalse(floor.kicks());
        assertFalse(floor.wallTap());
        assertEquals(0.0, Settle.axisHit(0.5, 0.0, false, false).speed(), "ceiling");
    }

    @Test
    void heavyNeverFullBounces() {
        assertEquals(0.0, Settle.bounceShare(true, SLIME_SHARE, 0.0));
        assertEquals(0.0, Settle.bounceShare(true, 0.0, SLIME_SHARE));
        Settle.AxisHit anvilOnSlime = Settle.axisHit(-0.8, Settle.bounceShare(true, SLIME_SHARE, 0.0), true, false);
        assertEquals(0.0, anvilOnSlime.speed());
        assertFalse(anvilOnSlime.kicks());
        // Even a share passed in by mistake does nothing for a heavy block.
        assertEquals(0.0, Settle.axisHit(-0.8, SLIME_SHARE, true, false).speed());
    }

    @Test
    void fullBouncesKeepTheirShareAndSmallOnesStop() {
        assertEquals(0.8 * 0.8, Settle.bounceBack(-0.8, 0.8), 1e-9);
        assertEquals(-0.8 * 0.8, Settle.bounceBack(0.8, 0.8), 1e-9);
        // Gravity alone (0.04 a tick) must never make a resting block bounce, even on slime.
        assertEquals(0.0, Settle.bounceBack(-0.04, 0.8));
        assertFalse(Settle.axisHit(-0.04, 0.8, false, false).kicks());
    }

    // --- floors ---

    @Test
    void onlyIceIsSlippery() {
        assertTrue(Settle.slippery(ICE));
        assertTrue(Settle.slippery(BLUE_ICE));
        assertTrue(Settle.slippery(0.95), "modded ice");
        assertFalse(Settle.slippery(STONE));
        assertFalse(Settle.slippery(SLIME));
        assertFalse(Settle.slippery(0.9));
    }

    @Test
    void offIceABlockStopsDeadOnTheFloor() {
        for (Throwables.Weight weight : Throwables.Weight.values()) {
            assertEquals(0.0, Settle.groundSpeed(LANDING_SPEED, STONE, weight), weight.name());
            assertEquals(0.0, Settle.groundSpeed(LANDING_SPEED, SLIME, weight), weight.name());
        }
        assertEquals(0.0, slide(LANDING_SPEED, STONE, LIGHT));
    }

    @Test
    void onIceItSlides() {
        assertTrue(slide(LANDING_SPEED, ICE, LIGHT) > 1.5, "ice " + slide(LANDING_SPEED, ICE, LIGHT));
        assertTrue(slide(LANDING_SPEED, BLUE_ICE, LIGHT) > 1.5, "blue ice " + slide(LANDING_SPEED, BLUE_ICE, LIGHT));
        assertTrue(slide(LANDING_SPEED, ICE, NORMAL) > 1.5, "gravel on ice " + slide(LANDING_SPEED, ICE, NORMAL));
    }

    @Test
    void anAnvilBarelySlidesOnIce() {
        for (double landing : new double[] {0.1, 0.4, 0.95, 3.0}) {
            for (double floor : new double[] {ICE, BLUE_ICE}) {
                double distance = slide(landing, floor, HEAVY);
                assertTrue(distance <= Settle.HEAVY_MAX_SLIDE + 1e-6, "anvil slid " + distance + " from " + landing);
            }
        }
        assertTrue(slide(0.4, ICE, HEAVY) > 0.3, "it does still slide a bit");
    }

    @Test
    void heavyBlocksGripHarder() {
        assertTrue(Settle.grip(ICE, HEAVY) < Settle.grip(ICE, NORMAL));
        assertTrue(Settle.grip(ICE, NORMAL) < Settle.grip(ICE, LIGHT));
    }

    // --- placing ---

    @Test
    void itPlacesAsSoonAsItCan() {
        // Not on ice: on the ground, not going up, the spot holds it: placed, sideways speed or not.
        assertTrue(Settle.placeNow(false, true, 0.0, 0.5));
        assertTrue(Settle.placeNow(false, true, -0.04, 0.0));
        // On ice it waits until it has stopped.
        assertFalse(Settle.placeNow(true, true, 0.0, 0.5));
        assertTrue(Settle.placeNow(true, true, 0.0, 0.01));
        // Still going up (a slime bounce): never.
        assertFalse(Settle.placeNow(false, true, 0.3, 0.0));
        assertFalse(Settle.placeNow(true, true, 0.3, 0.0));
        // The spot won't hold it: not placed here (it looks for a spot instead).
        assertFalse(Settle.placeNow(false, false, 0.0, 0.0));
        assertTrue(Settle.mayStop(false, 0.0, 0.5), "so it searches right away");
        assertFalse(Settle.mayStop(true, 0.0, 0.5), "but on ice only once stopped");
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

    /**
     * Distance covered on the ground after landing at {@code speed}, the way the game runs it: the
     * ground rule each tick, then air drag, then the next tick's move.
     */
    private static double slide(double speed, double friction, Throwables.Weight weight) {
        double distance = 0;
        for (int tick = 0; tick < 1000; tick++) {
            speed = Settle.groundSpeed(speed, friction, weight) * Settle.AIR_DRAG;
            if (speed < 0.001) {
                break;
            }
            distance += speed;
        }
        return distance;
    }
}
