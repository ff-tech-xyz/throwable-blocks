package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;

/**
 * What the surfaces a thrown block touches do to it. Ice (and anything as slippery) lets it slide,
 * grippier the heavier it is, a heavy block only about {@link #HEAVY_MAX_SLIDE}; any other floor
 * stops it dead. Honey is sticky: a thrown honey block, or anything thrown at a honey face, stops
 * dead on that collision and is placed where it is, before every bounce or floor rule.
 */
public final class Surface {
    /** Below this speed (blocks per tick) a block counts as stopped. */
    static final double STOPPED_SPEED = 0.02;
    /** Floors with a friction above this (ice 0.98, blue ice 0.989, modded ice) let blocks slide. */
    private static final double SLIPPERY_FRICTION = 0.9;
    /** About how far a heavy block may still slide on ice once it is on the ground. */
    static final double HEAVY_MAX_SLIDE = 0.5;
    /** Vanilla's ground-grip multiplier for anything walking, used so floors feel the same as for mobs. */
    private static final double GROUND_GRIP = 0.91;
    /** Vanilla's falling-block air drag, applied at the end of every tick. */
    static final double AIR_DRAG = 0.98;
    /** How close to a block face counts as touching it (for honey and slime). */
    static final double TOUCH_MARGIN = 0.05;

    private Surface() {}

    /**
     * Honey: on a real collision this tick (a wall, ceiling or floor, never just flying past), if
     * the thrown block is honey or it touches honey on any side, it stops dead and is placed in its
     * own cell, unsupported if need be (on a wall, under a ceiling). True if that happened (placed,
     * or dropped because its thrower may not build there); false if the cell can't take it, and
     * the normal rules carry on. A gravity block placed this way then falls as a vanilla falling block.
     */
    static boolean stick(ServerLevel level, FallingBlockEntity block, ThrownState state) {
        if (!block.horizontalCollision && !block.verticalCollision) {
            return false;
        }
        boolean sticky = Throwables.sticky(block.getBlockState().getBlock()) || touchingHoney(level, block);
        return sticky && Landing.place(level, block, state, block.blockPosition()) != Landing.Placed.NO_ROOM;
    }

    private static boolean touchingHoney(ServerLevel level, FallingBlockEntity block) {
        for (BlockPos pos : BlockPos.betweenClosed(block.getBoundingBox().inflate(TOUCH_MARGIN))) {
            if (Throwables.sticky(level.getBlockState(pos).getBlock())) {
                return true;
            }
        }
        return false;
    }

    /** Ice and anything as slick (friction above 0.9) lets a thrown block slide. */
    static boolean slippery(double friction) {
        return friction > SLIPPERY_FRICTION;
    }

    /**
     * Sideways speed kept this tick by a block on the ground: none off ice; on ice the grip by
     * weight, with a heavy block cut so it slides at most about {@link #HEAVY_MAX_SLIDE} more.
     */
    static double groundSpeed(double speed, double friction, Throwables.Weight weight) {
        if (!slippery(friction)) {
            return 0.0;
        }
        double grip = grip(friction, weight);
        double kept = speed * grip;
        return weight.heavy() ? Math.min(kept, maxHeavySlideSpeed(grip)) : kept;
    }

    /**
     * The speed from which a block covers exactly {@link #HEAVY_MAX_SLIDE} more: it moves
     * speed * drag next tick, then that times grip * drag each tick after, a geometric series.
     */
    static double maxHeavySlideSpeed(double grip) {
        return HEAVY_MAX_SLIDE * (1.0 - grip * AIR_DRAG) / AIR_DRAG;
    }

    /**
     * Speed kept per tick sliding on ice: the floor's own slipperiness (ice, blue ice, modded
     * blocks...) with vanilla's walking grip, made grippier by weight.
     */
    static double grip(double floorSlipperiness, Throwables.Weight weight) {
        double loss = (1.0 - floorSlipperiness * GROUND_GRIP) * Math.sqrt(weight.value());
        return Math.clamp(1.0 - loss, 0.0, 0.99);
    }

    /** The friction of the block it is standing on (vanilla's "slipperiness"). */
    static double floorFriction(ServerLevel level, FallingBlockEntity block) {
        return level.getBlockState(block.getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction();
    }
}
