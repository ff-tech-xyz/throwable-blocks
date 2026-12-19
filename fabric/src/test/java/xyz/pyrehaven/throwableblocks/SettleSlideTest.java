package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The settle slide to a spot that holds the block, and the hop by weight. */
final class SettleSlideTest {
    private static final Throwables.Weight LIGHT = Throwables.Weight.LIGHT;
    private static final Throwables.Weight NORMAL = Throwables.Weight.NORMAL;
    private static final Throwables.Weight HEAVY = Throwables.Weight.HEAVY;

    @Test
    void theSettleSlidePointsAtTheSpot() {
        // From the middle of a slab cell toward the cell two blocks east.
        Jitter.Flat step = SettleSlide.settleStep(0.5, 0.5, 2.5, 0.5);
        assertTrue(step.x() > 0, "east " + step);
        assertEquals(0.0, step.z(), 1e-12);
        double speed = Math.hypot(step.x(), step.z());
        assertTrue(speed >= SettleSlide.SETTLE_MIN_SPEED - 1e-12 && speed <= SettleSlide.SETTLE_MAX_SPEED + 1e-12, "speed " + speed);
        // Diagonal: straight at it.
        Jitter.Flat diagonal = SettleSlide.settleStep(0.0, 0.0, -1.0, 1.0);
        assertTrue(diagonal.x() < 0 && diagonal.z() > 0, diagonal.toString());
        assertEquals(-diagonal.x(), diagonal.z(), 1e-12);
    }

    @Test
    void theSettleSlideNeverOvershootsAndSlowsNearTheSpot() {
        for (double distance : new double[] {0.0, 0.005, 0.05, 0.1, 0.3, 0.5, 1.0, 2.0, 2.9}) {
            Jitter.Flat step = SettleSlide.settleStep(0.0, 0.0, distance, 0.0);
            double length = Math.hypot(step.x(), step.z());
            assertTrue(length <= distance + 1e-12, "step " + length + " at " + distance);
            assertTrue(length <= SettleSlide.SETTLE_MAX_SPEED + 1e-12, "step " + length + " at " + distance);
        }
        double far = SettleSlide.settleStep(0.0, 0.0, 2.0, 0.0).x();
        double near = SettleSlide.settleStep(0.0, 0.0, 0.5, 0.0).x();
        double nearer = SettleSlide.settleStep(0.0, 0.0, 0.05, 0.0).x();
        assertTrue(far > near && near > nearer, far + " > " + near + " > " + nearer);
        assertEquals(0.05, nearer, 1e-12, "the last step is exactly what is left");
        assertEquals(0.0, SettleSlide.settleStep(1.5, 1.5, 1.5, 1.5).x());
    }

    @Test
    void slidingTickByTickArrivesWithoutPassingTheCentre() {
        // The game: the step is set, air drag, then the next tick moves it.
        double x = 0.2;
        double target = 2.5;
        double last = target - x;
        for (int tick = 0; tick < 100 && target - x > 1e-3; tick++) {
            x += SettleSlide.settleStep(x, 0.5, target, 0.5).x() * Surface.AIR_DRAG;
            double left = target - x;
            assertTrue(left >= 0, "passed the centre at tick " + tick + ": " + x);
            assertTrue(left < last, "always closer");
            last = left;
        }
        assertTrue(x >= 2.0, "reached the spot's cell, " + x);
    }

    @Test
    void reachMatchesTheSearch() {
        assertTrue(SettleSlide.inReach(2, 0, -2, true));
        assertTrue(SettleSlide.inReach(1, 1, 0, true), "light can go up a step");
        assertTrue(SettleSlide.inReach(0, -1, 1, false));
        assertFalse(SettleSlide.inReach(1, 1, 0, false), "heavy can't climb");
        assertFalse(SettleSlide.inReach(3, 0, 0, true));
        assertFalse(SettleSlide.inReach(0, -2, 1, true), "fell off a ledge");
        assertFalse(SettleSlide.inReach(0, 0, 0, true), "its own cell is never the spot");
    }

    @Test
    void hopsShrinkWithWeightAndHeavyNeverHops() {
        assertEquals(1.0, SettleSlide.hopScale(LIGHT), 1e-12);
        assertEquals(0.75, SettleSlide.hopScale(NORMAL), 1e-12);
        assertEquals(0.375, SettleSlide.hopScale(new Throwables.Weight(2.25)), 1e-12);
        assertEquals(0.0, SettleSlide.hopScale(HEAVY), 1e-12);
        assertEquals(SettleSlide.HOP, SettleSlide.hopSpeed(false, LIGHT), 1e-12);
        assertEquals(SettleSlide.STEP_HOP, SettleSlide.hopSpeed(true, LIGHT), 1e-12);
        assertEquals(0.75 * SettleSlide.HOP, SettleSlide.hopSpeed(false, NORMAL), 1e-12);
        assertEquals(0.0, SettleSlide.hopSpeed(true, HEAVY), 1e-12);
        // Sand and gravel still get up a step; anything too heavy to hop that high doesn't look up.
        assertTrue(SettleSlide.climbs(LIGHT));
        assertTrue(SettleSlide.climbs(NORMAL), "gravel rises " + SettleSlide.rise(SettleSlide.hopSpeed(true, NORMAL)));
        assertFalse(SettleSlide.climbs(new Throwables.Weight(2.25)));
        assertFalse(SettleSlide.climbs(HEAVY));
        assertEquals(0.0, SettleSlide.rise(0.0));
        assertEquals(0.0, SettleSlide.rise(SettleSlide.GRAVITY));
        assertTrue(SettleSlide.rise(0.45) > SettleSlide.rise(0.32));
    }

    @Test
    void climbsIsTheSameAnswerEveryTime() {
        // Cached per weight: asking again gives the same answer as working it out.
        for (double w = 1.0; w <= 3.0; w += 0.1) {
            Throwables.Weight weight = new Throwables.Weight(w);
            boolean worked = !weight.heavy() && SettleSlide.rise(SettleSlide.hopSpeed(true, weight)) >= SettleSlide.STEP_HEIGHT;
            assertEquals(worked, SettleSlide.climbs(weight), "weight " + w);
            assertEquals(worked, SettleSlide.climbs(new Throwables.Weight(w)), "weight " + w + " again");
        }
    }
}
