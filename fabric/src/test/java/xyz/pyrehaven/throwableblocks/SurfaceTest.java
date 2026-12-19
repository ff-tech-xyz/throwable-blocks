package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Floors: stop dead off ice, slide on it, grippier and shorter the heavier the block. */
final class SurfaceTest {
    /** Vanilla friction: most blocks 0.6, slime 0.8, ice and packed ice 0.98, blue ice 0.989. */
    private static final double STONE = 0.6;
    private static final double SLIME = 0.8;
    private static final double ICE = 0.98;
    private static final double BLUE_ICE = 0.989;
    /** Roughly how fast a sand block is still moving sideways when a flat throw lands. */
    private static final double LANDING_SPEED = 0.95;
    private static final Throwables.Weight LIGHT = Throwables.Weight.LIGHT;
    private static final Throwables.Weight NORMAL = Throwables.Weight.NORMAL;
    private static final Throwables.Weight HEAVY = Throwables.Weight.HEAVY;

    @Test
    void onlyIceIsSlippery() {
        assertTrue(Surface.slippery(ICE));
        assertTrue(Surface.slippery(BLUE_ICE));
        assertTrue(Surface.slippery(0.95), "modded ice");
        assertFalse(Surface.slippery(STONE));
        assertFalse(Surface.slippery(SLIME));
        assertFalse(Surface.slippery(0.9));
    }

    @Test
    void offIceABlockStopsDeadOnTheFloor() {
        for (Throwables.Weight weight : List.of(LIGHT, NORMAL, Throwables.Weight.fromHardness(2.0F), HEAVY)) {
            assertEquals(0.0, Surface.groundSpeed(LANDING_SPEED, STONE, weight), weight.toString());
            assertEquals(0.0, Surface.groundSpeed(LANDING_SPEED, SLIME, weight), weight.toString());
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
                assertTrue(distance <= Surface.HEAVY_MAX_SLIDE + 1e-6, "anvil slid " + distance + " from " + landing);
            }
        }
        assertTrue(slide(0.4, ICE, HEAVY) > 0.3, "it does still slide a bit");
    }

    @Test
    void heavyBlocksGripHarder() {
        assertTrue(Surface.grip(ICE, HEAVY) < Surface.grip(ICE, NORMAL));
        assertTrue(Surface.grip(ICE, NORMAL) < Surface.grip(ICE, LIGHT));
    }

    /**
     * Distance covered on the ground after landing at {@code speed}, the way the game runs it: the
     * ground rule each tick, then air drag, then the next tick's move.
     */
    private static double slide(double speed, double friction, Throwables.Weight weight) {
        double distance = 0;
        for (int tick = 0; tick < 1000; tick++) {
            speed = Surface.groundSpeed(speed, friction, weight) * Surface.AIR_DRAG;
            if (speed < 0.001) {
                break;
            }
            distance += speed;
        }
        return distance;
    }
}
