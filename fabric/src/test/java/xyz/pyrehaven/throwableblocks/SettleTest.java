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

    @Test
    void sandSlidesAboutOneBlockOnStone() {
        double distance = slide(LANDING_SPEED, Settle.grip(STONE, Config.BlockSettings.DEFAULT));
        assertTrue(distance > 0.7 && distance < 1.5, "slid " + distance);
    }

    @Test
    void iceMakesItSlideMuchFurther() {
        double onStone = slide(LANDING_SPEED, Settle.grip(STONE, Config.BlockSettings.DEFAULT));
        double onIce = slide(LANDING_SPEED, Settle.grip(ICE, Config.BlockSettings.DEFAULT));
        assertTrue(onIce > onStone * 4, "ice " + onIce + " vs stone " + onStone);
    }

    @Test
    void heavyBlocksGripHarderAndSlideSettingLoosens() {
        Config.BlockSettings sand = Config.BlockSettings.DEFAULT;
        assertTrue(Settle.grip(STONE, sand.withWeight(3)) < Settle.grip(STONE, sand));
        assertTrue(Settle.grip(STONE, sand.withSlide(2)) > Settle.grip(STONE, sand));
        assertEquals(0.0, Settle.grip(STONE, sand.withWeight(100)));
        // A heavy block barely slides on stone but still moves on ice.
        assertTrue(slide(0.4, Settle.grip(STONE, sand.withWeight(2.5))) < 0.2);
        assertTrue(slide(0.4, Settle.grip(ICE, sand.withWeight(2.5))) > 0.8);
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
