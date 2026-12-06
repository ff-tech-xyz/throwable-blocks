package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import java.util.List;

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
                double light = Settle.wallBack(signed, Settle.WALL_BOUNCE);
                double heavy = Settle.wallBack(signed, Settle.HEAVY_WALL_BOUNCE);
                assertTrue(Math.abs(light) <= 0.25 + 1e-9, "light " + light + " at " + signed);
                assertTrue(Math.abs(heavy) <= 0.0625 + 1e-9, "heavy " + heavy + " at " + signed);
                assertTrue(light * signed < 0, "light goes back, " + light + " at " + signed);
                assertTrue(heavy * signed < 0, "heavy goes back, " + heavy + " at " + signed);
            }
        }
        // A fifth of the speed until the cap.
        assertEquals(-0.02, Settle.wallBack(0.1, Settle.WALL_BOUNCE), 1e-9);
        assertEquals(0.1, Settle.wallBack(-0.5, Settle.WALL_BOUNCE), 1e-9);
        // A fast throw hits exactly the cap.
        assertEquals(-0.24, Settle.wallBack(1.2, Settle.WALL_BOUNCE), 1e-12);
        assertEquals(-0.25, Settle.wallBack(1.5, Settle.WALL_BOUNCE), 1e-12);
        assertEquals(0.25, Settle.wallBack(-3.0, Settle.WALL_BOUNCE), 1e-12);
        assertEquals(-1.0 / 16.0, Settle.wallBack(1.2, Settle.HEAVY_WALL_BOUNCE), 1e-12);
        assertEquals(1.0 / 16.0, Settle.wallBack(-3.0, Settle.HEAVY_WALL_BOUNCE), 1e-12);
    }

    @Test
    void tinyWallTapsAreNone() {
        assertEquals(0.0, Settle.wallBack(0.02, Settle.WALL_BOUNCE));
        assertEquals(0.0, Settle.wallBack(-0.024, Settle.HEAVY_WALL_BOUNCE));
        assertEquals(0.0, Settle.wallBack(0.0, Settle.WALL_BOUNCE));
        // An anvil's tap is below the full-bounce threshold but still happens.
        assertEquals(-0.03, Settle.wallBack(0.15, Settle.HEAVY_WALL_BOUNCE), 1e-12);
    }

    @Test
    void anOrdinaryWallHitIsATapWithoutKick() {
        Settle.AxisHit hit = Settle.axisHit(3.0, Settle.bounceShare(false, 0.0, 0.0), LIGHT, true);
        assertEquals(-0.25, hit.speed(), 1e-12);
        assertTrue(hit.wallTap());
        assertFalse(hit.kicks());
        Settle.AxisHit anvilOnSlimeWall = Settle.axisHit(0.4, Settle.bounceShare(true, SLIME_SHARE, 0.0), HEAVY, true);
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
        Settle.AxisHit slime = Settle.axisHit(-0.8, Settle.bounceShare(false, 0.0, SLIME_SHARE), LIGHT, false);
        assertEquals(0.64, slime.speed(), 1e-9);
        assertTrue(slime.kicks());
        assertFalse(slime.wallTap());
        Settle.AxisHit slimeWall = Settle.axisHit(1.0, SLIME_SHARE, LIGHT, true);
        assertEquals(-0.8, slimeWall.speed(), 1e-9);
        assertFalse(slimeWall.wallTap(), "a slime wall is a full bounce, not a tap");
        // Sand on stone: ordinary, no bounce off the floor or ceiling.
        assertEquals(0.0, Settle.bounceShare(false, 0.0, 0.0));
        Settle.AxisHit floor = Settle.axisHit(-0.8, 0.0, LIGHT, false);
        assertEquals(0.0, floor.speed());
        assertFalse(floor.kicks());
        assertFalse(floor.wallTap());
        assertEquals(0.0, Settle.axisHit(0.5, 0.0, LIGHT, false).speed(), "ceiling");
    }

    @Test
    void heavyNeverFullBounces() {
        assertEquals(0.0, Settle.bounceShare(true, SLIME_SHARE, 0.0));
        assertEquals(0.0, Settle.bounceShare(true, 0.0, SLIME_SHARE));
        Settle.AxisHit anvilOnSlime = Settle.axisHit(-0.8, Settle.bounceShare(true, SLIME_SHARE, 0.0), HEAVY, false);
        assertEquals(0.0, anvilOnSlime.speed());
        assertFalse(anvilOnSlime.kicks());
        // Even a share passed in by mistake does nothing for a heavy block.
        assertEquals(0.0, Settle.axisHit(-0.8, SLIME_SHARE, HEAVY, false).speed());
    }

    @Test
    void fullBouncesKeepTheirShareAndSmallOnesStop() {
        assertEquals(0.8 * 0.8, Settle.bounceBack(-0.8, 0.8), 1e-9);
        assertEquals(-0.8 * 0.8, Settle.bounceBack(0.8, 0.8), 1e-9);
        // Gravity alone (0.04 a tick) must never make a resting block bounce, even on slime.
        assertEquals(0.0, Settle.bounceBack(-0.04, 0.8));
        assertFalse(Settle.axisHit(-0.04, 0.8, LIGHT, false).kicks());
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
        for (Throwables.Weight weight : List.of(LIGHT, NORMAL, Throwables.Weight.fromHardness(2.0F), HEAVY)) {
            assertEquals(0.0, Settle.groundSpeed(LANDING_SPEED, STONE, weight), weight.toString());
            assertEquals(0.0, Settle.groundSpeed(LANDING_SPEED, SLIME, weight), weight.toString());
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

    // --- settle slide (stopped where it can't be placed) ---

    @Test
    void theSettleSlidePointsAtTheSpotWithoutAHop() {
        // From the middle of a slab cell toward the cell two blocks east.
        Jitter.Flat step = Settle.settleStep(0.5, 0.5, 2.5, 0.5);
        assertTrue(step.x() > 0, "east " + step);
        assertEquals(0.0, step.z(), 1e-12);
        assertSpeedBetween(step, Settle.SETTLE_MIN_SPEED, Settle.SETTLE_MAX_SPEED);
        // Diagonal: straight at it.
        Jitter.Flat diagonal = Settle.settleStep(0.0, 0.0, -1.0, 1.0);
        assertTrue(diagonal.x() < 0 && diagonal.z() > 0, diagonal.toString());
        assertEquals(-diagonal.x(), diagonal.z(), 1e-12);
        // A same-level or lower spot never needs a hop, light or heavy; it just slides (y = 0) and drops.
        for (boolean heavy : new boolean[] {false, true}) {
            assertFalse(Settle.mustHop(64, 64, 0, heavy), "level, heavy " + heavy);
            assertFalse(Settle.mustHop(63, 64, 0, heavy), "lower, heavy " + heavy);
        }
    }

    @Test
    void theSettleSlideNeverOvershootsAndSlowsNearTheSpot() {
        for (double distance : new double[] {0.0, 0.005, 0.05, 0.1, 0.3, 0.5, 1.0, 2.0, 2.9}) {
            Jitter.Flat step = Settle.settleStep(0.0, 0.0, distance, 0.0);
            double length = Math.hypot(step.x(), step.z());
            assertTrue(length <= distance + 1e-12, "step " + length + " at " + distance);
            assertTrue(length <= Settle.SETTLE_MAX_SPEED + 1e-12, "step " + length + " at " + distance);
        }
        double far = Settle.settleStep(0.0, 0.0, 2.0, 0.0).x();
        double near = Settle.settleStep(0.0, 0.0, 0.5, 0.0).x();
        double nearer = Settle.settleStep(0.0, 0.0, 0.05, 0.0).x();
        assertTrue(far > near && near > nearer, far + " > " + near + " > " + nearer);
        assertEquals(0.05, nearer, 1e-12, "the last step is exactly what is left");
        assertEquals(0.0, Settle.settleStep(1.5, 1.5, 1.5, 1.5).x());
    }

    @Test
    void slidingTickByTickArrivesWithoutPassingTheCentre() {
        // The game: the step is set, air drag, then the next tick moves it.
        double x = 0.2;
        double target = 2.5;
        double last = target - x;
        for (int tick = 0; tick < 100 && target - x > 1e-3; tick++) {
            x += Settle.settleStep(x, 0.5, target, 0.5).x() * Settle.AIR_DRAG;
            double left = target - x;
            assertTrue(left >= 0, "passed the centre at tick " + tick + ": " + x);
            assertTrue(left < last, "always closer");
            last = left;
        }
        assertTrue(x >= 2.0, "reached the spot's cell, " + x);
    }

    @Test
    void itOnlyHopsWhenItCantSlide() {
        // A step up: hop.
        assertTrue(Settle.mustHop(65, 64, 0, false));
        // Stuck (a wall, a corner) for long enough: hop; not before.
        assertFalse(Settle.mustHop(64, 64, Settle.STUCK_TICKS - 1, false));
        assertTrue(Settle.mustHop(64, 64, Settle.STUCK_TICKS, false));
        // Heavy blocks never hop.
        assertFalse(Settle.mustHop(65, 64, 0, true));
        assertFalse(Settle.mustHop(64, 64, Settle.STUCK_TICKS + 5, true));
    }

    @Test
    void progressIsCountedTickByTick() {
        int stuck = 0;
        for (int tick = 1; tick <= Settle.STUCK_TICKS; tick++) {
            stuck = Settle.progressTicks(stuck, 0.002);
            assertEquals(tick, stuck);
        }
        assertEquals(0, Settle.progressTicks(stuck, 0.05), "moving again starts over");
        assertEquals(0, Settle.progressTicks(0, Double.POSITIVE_INFINITY), "the first look counts as moving");
        assertEquals(1, Settle.progressTicks(0, Settle.NO_PROGRESS / 2));
    }

    @Test
    void theSpotIsKeptWhileItStillHoldsTheBlock() {
        // Tick after tick, still placeable and in reach: never picked again, so no corner-to-corner ping-pong.
        for (int stuck = 0; stuck < 10; stuck++) {
            assertTrue(Settle.keepTarget(true, true, true, stuck, false), "light, stuck " + stuck);
        }
        assertTrue(Settle.keepTarget(true, true, true, Settle.STUCK_TICKS - 1, true));
        // Picked again only when it no longer holds the block, is out of reach, or a heavy block is stuck.
        assertFalse(Settle.keepTarget(false, true, true, 0, false), "nothing picked yet");
        assertFalse(Settle.keepTarget(true, false, true, 0, false), "no longer placeable");
        assertFalse(Settle.keepTarget(true, true, false, 0, false), "fell out of reach");
        assertFalse(Settle.keepTarget(true, true, true, Settle.STUCK_TICKS, true), "heavy and stuck");
    }

    @Test
    void reachMatchesTheSearch() {
        assertTrue(Settle.inReach(2, 0, -2, true));
        assertTrue(Settle.inReach(1, 1, 0, true), "light can go up a step");
        assertTrue(Settle.inReach(0, -1, 1, false));
        assertFalse(Settle.inReach(1, 1, 0, false), "heavy can't climb");
        assertFalse(Settle.inReach(3, 0, 0, true));
        assertFalse(Settle.inReach(0, -2, 1, true), "fell off a ledge");
        assertFalse(Settle.inReach(0, 0, 0, true), "its own cell is never the spot");
    }

    @Test
    void theFloorDoesntStopASettleSlide() {
        // Thrown and landed on stone: the floor stops it dead.
        assertTrue(Settle.floorRule(false, false, true, 0.0));
        // Settle-sliding on the same floor: the slide is kept.
        assertFalse(Settle.floorRule(true, false, true, 0.0));
        assertFalse(Settle.floorRule(true, false, true, -0.04));
        // As before: not on a wall-tap tick, not in the air, not while going up.
        assertFalse(Settle.floorRule(false, true, true, 0.0));
        assertFalse(Settle.floorRule(false, false, false, 0.0));
        assertFalse(Settle.floorRule(false, false, true, 0.3));
    }

    private static void assertSpeedBetween(Jitter.Flat step, double min, double max) {
        double speed = Math.hypot(step.x(), step.z());
        assertTrue(speed >= min - 1e-12 && speed <= max + 1e-12, "speed " + speed);
    }

    /**
     * Distance covered on the ground after landing at {@code speed}, the way the game runs it: the
     * ground rule each tick, then air drag, then the next tick's move.
     */
    @Test
    void theWallTapCapShrinksWithWeight() {
        assertEquals(0.25, Settle.wallCap(LIGHT), 1e-12);
        assertEquals(0.25, Settle.wallCap(NORMAL), 1e-12);
        assertEquals(0.15625, Settle.wallCap(new Throwables.Weight(2.25)), 1e-12);
        assertEquals(0.0625, Settle.wallCap(HEAVY), 1e-12);
        // An anvil taps back exactly as before, through the weight.
        assertEquals(-1.0 / 16.0, Settle.axisHit(1.2, 0.0, HEAVY, true).speed(), 1e-12);
        assertEquals(-0.25, Settle.axisHit(1.5, 0.0, LIGHT, true).speed(), 1e-12);
        double previous = Double.POSITIVE_INFINITY;
        for (double w = 1.0; w <= 3.0; w += 0.05) {
            double cap = Settle.wallCap(new Throwables.Weight(w));
            assertTrue(cap <= previous + 1e-12, "never grows with weight, at " + w);
            previous = cap;
        }
    }

    @Test
    void hopsShrinkWithWeightAndHeavyNeverHops() {
        assertEquals(1.0, Settle.hopScale(LIGHT), 1e-12);
        assertEquals(0.75, Settle.hopScale(NORMAL), 1e-12);
        assertEquals(0.375, Settle.hopScale(new Throwables.Weight(2.25)), 1e-12);
        assertEquals(0.0, Settle.hopScale(HEAVY), 1e-12);
        assertEquals(Settle.HOP, Settle.hopSpeed(false, LIGHT), 1e-12);
        assertEquals(Settle.STEP_HOP, Settle.hopSpeed(true, LIGHT), 1e-12);
        assertEquals(0.75 * Settle.HOP, Settle.hopSpeed(false, NORMAL), 1e-12);
        assertEquals(0.0, Settle.hopSpeed(true, HEAVY), 1e-12);
        // Sand and gravel still get up a step; anything too heavy to hop that high doesn't look up.
        assertTrue(Settle.climbs(LIGHT));
        assertTrue(Settle.climbs(NORMAL), "gravel rises " + Settle.rise(Settle.hopSpeed(true, NORMAL)));
        assertFalse(Settle.climbs(new Throwables.Weight(2.25)));
        assertFalse(Settle.climbs(HEAVY));
        assertEquals(0.0, Settle.rise(0.0));
        assertEquals(0.0, Settle.rise(Settle.GRAVITY));
        assertTrue(Settle.rise(0.45) > Settle.rise(0.32));
    }

    // --- honey: sticky ---

    @Test
    void thrownHoneySticksOnItsFirstCollisionWithAnything() {
        // Wall, ceiling or floor: all just "collided" this tick; what it hit doesn't matter.
        for (boolean touchedHoney : new boolean[] {false, true}) {
            assertTrue(Settle.sticks(true, touchedHoney, true));
            assertEquals(Settle.Impact.STICK, Settle.impact(false, true, touchedHoney, true));
        }
        assertFalse(Settle.sticks(true, false, false), "still flying: no stick");
        assertEquals(Settle.Impact.NORMAL, Settle.impact(false, true, false, false));
    }

    @Test
    void honeyIntoSlimeSticksInsteadOfBouncing() {
        // A light block on a slime face would get a full, kicking bounce...
        Settle.AxisHit bounce = Settle.axisHit(-0.8, Settle.bounceShare(false, SLIME_SHARE, 0.0), LIGHT, false);
        assertTrue(bounce.kicks());
        // ...but thrown honey hitting slime sticks first (honey wins).
        assertEquals(Settle.Impact.STICK, Settle.impact(false, true, false, true));
    }

    @Test
    void slimeThrownIntoHoneySticksInsteadOfBouncing() {
        // A thrown slime block bounces off anything on its own...
        Settle.AxisHit bounce = Settle.axisHit(0.8, Settle.bounceShare(false, 0.0, SLIME_SHARE), LIGHT, true);
        assertTrue(bounce.kicks());
        // ...but a honey face catches it.
        assertTrue(Settle.sticks(false, true, true));
        assertEquals(Settle.Impact.STICK, Settle.impact(false, false, true, true));
    }

    @Test
    void anyBlockIntoHoneyOnAnyFaceSticks() {
        // Sand onto honey's top (floor hit), its side (wall hit) or its bottom (ceiling hit): the
        // touch box covers every face, and any real collision with honey in it sticks.
        for (String face : List.of("top", "side", "bottom")) {
            assertTrue(Settle.sticks(false, true, true), face);
            assertEquals(Settle.Impact.STICK, Settle.impact(false, false, true, true), face);
        }
        // Gliding past honey without colliding with anything doesn't count.
        assertFalse(Settle.sticks(false, true, false));
        assertEquals(Settle.Impact.NORMAL, Settle.impact(false, false, true, false));
    }

    @Test
    void nothingHoneyMeansTheNormalRules() {
        assertFalse(Settle.sticks(false, false, true));
        assertFalse(Settle.sticks(false, false, false));
        assertEquals(Settle.Impact.NORMAL, Settle.impact(false, false, false, true));
        assertEquals(Settle.Impact.NORMAL, Settle.impact(false, false, false, false));
    }

    @Test
    void stickyPlacementIgnoresWhetherItWouldKeepFalling() {
        // Hanging on a wall or under a ceiling: nothing under it, still fine for a sticky placement...
        assertTrue(Settle.stickyPlaceable(true, true));
        // ...where a normal landing there would keep falling.
        assertFalse(Settle.placeable(true, true, true));
        assertTrue(Settle.placeable(true, false, true));
        // Both still need a free cell and a block that survives there.
        assertFalse(Settle.stickyPlaceable(false, true), "cell taken (or a moving piston)");
        assertFalse(Settle.stickyPlaceable(true, false), "can't survive there");
        assertFalse(Settle.stickyPlaceable(false, false));
        assertFalse(Settle.placeable(false, false, true));
        assertFalse(Settle.placeable(true, false, false));
    }

    @Test
    void shatterComesFirstThenStickThenEverythingElse() {
        // A shattering block (dripstone) is left to vanilla's landing, honey or not.
        for (boolean honey : new boolean[] {false, true}) {
            for (boolean touched : new boolean[] {false, true}) {
                for (boolean collided : new boolean[] {false, true}) {
                    assertEquals(Settle.Impact.SHATTER, Settle.impact(true, honey, touched, collided));
                }
            }
        }
        // Stick runs before every bounce, wall tap, floor/ice, jitter or settle-slide rule: those
        // only run on NORMAL, and these hits would all have triggered one of them.
        assertTrue(Settle.axisHit(1.2, 0.0, LIGHT, true).wallTap(), "a wall tap");
        assertTrue(Settle.groundSpeed(LANDING_SPEED, ICE, LIGHT) > 0, "an ice slide");
        assertTrue(Settle.floorRule(false, false, true, 0.0), "the floor rule");
        assertFalse(Settle.floorRule(true, false, true, 0.0), "a settle slide");
        assertEquals(Settle.Impact.STICK, Settle.impact(false, false, true, true), "wall/floor/ice into honey");
        assertEquals(Settle.Impact.STICK, Settle.impact(false, true, false, true), "thrown honey");
        // While settle-sliding the floor collides every tick, so sliding into honey sticks too.
        assertEquals(Settle.Impact.STICK, Settle.impact(false, false, true, true), "settle slide into honey");
    }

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
