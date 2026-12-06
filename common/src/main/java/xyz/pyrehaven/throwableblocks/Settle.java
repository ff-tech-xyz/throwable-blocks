package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * How a thrown falling block comes to rest. Vanilla places a falling block the instant it touches
 * the ground, and breaks it if that exact spot won't hold it. A thrown block instead:
 * <ul>
 *   <li><b>Full bounce</b> only with slime: a thrown slime block bounces off anything, and any block
 *   bounces off a slime face (slime's share, 0.8). Heavy blocks never full-bounce.</li>
 *   <li><b>Walls</b> (anything else): a tiny bounce back, a fifth of the speed but at most 1/4 block
 *   (down to 1/16 for the heaviest, by weight: {@link #wallCap}), then on the next tick all sideways
 *   speed is dropped and it falls straight down the wall.</li>
 *   <li><b>Ceilings and floors</b> (anything else): no bounce. On the floor it only slides on ice
 *   (friction above 0.9), with grip by weight and heavy blocks cut to about half a block; on any
 *   other floor it stops dead.</li>
 *   <li><b>Placing:</b> as soon as it is on a non-icy floor where it can be placed, it is placed;
 *   on ice it waits until it has stopped. If it can't be placed where it is (a torch, a slab, an
 *   edge), it picks the nearest spot that works once and remembers it in {@link ThrownState}.</li>
 *   <li><b>Settle slide:</b> it then slides along the ground toward that spot's centre (no hop,
 *   only gravity, so it drops off an edge), {@link #SETTLE_MIN_SPEED} to {@link #SETTLE_MAX_SPEED}
 *   blocks a tick and slower near the spot, never past its centre. This slide is a deliberate roll:
 *   the floor doesn't stop it and walls don't tap it back (ice doesn't make it wait either). It is
 *   placed the first tick its cell holds it. Only a light block that can't slide hops (the old small
 *   hop, lower the heavier it is: {@link #hopScale}): when the spot is a step up, or when it has
 *   barely moved for {@link #STUCK_TICKS} ticks (a wall or a corner); then it slides again. Only
 *   blocks whose hop clears a step look for a spot a step up ({@link #climbs}). Heavy blocks
 *   never hop, they pick again. The spot is
 *   only picked again when it stops holding the block or is out of reach, so a block doesn't
 *   ping-pong between corners. If there is no spot, vanilla places or drops it.</li>
 * </ul>
 * After {@link #FLIGHT_LIMIT} ticks it stops trying and vanilla drops it as an item.
 *
 * <p>Slime bounces, ice slides, the nearest-spot tie pick, hops and the settle slide while it is
 * stuck carry a tiny random variation ({@link Jitter}, about 1/16 block) so piles spread out; wall
 * taps, floor landings and an unhindered settle slide don't.
 *
 * <p>Also, before any of the above ({@link #impact}): blocks set to shatter break on their first
 * landing like a falling stalactite, and honey is sticky. A thrown honey block stops dead on its
 * first collision with anything, and any thrown block that hits a honey face (top, side or bottom)
 * does too; either is placed in the cell it is in, unsupported if need be (on a wall, under a
 * ceiling; see {@link #stickyPlaceable}). Gravity blocks placed that way then fall as vanilla falling
 * blocks. If that cell can't take it, the normal rules above apply. Damage stays vanilla's: every
 * landing runs vanilla's own falling-block damage. Server side only.
 */
public final class Settle {
    /** Below this speed (blocks per tick) a block counts as stopped. */
    private static final double STOPPED_SPEED = 0.02;
    /** Full (slime) bounces weaker than this die out instead of jittering forever. */
    private static final double SMALLEST_BOUNCE = 0.06;
    /** Share of the speed a wall tap sends back. */
    private static final double WALL_SHARE = 0.2;
    /** Most a wall tap sends a block back (blocks per tick, and so blocks: it lasts one tick). */
    static final double WALL_BOUNCE = 0.25;
    /** Most a wall tap sends the heaviest blocks back: one pixel. */
    static final double HEAVY_WALL_BOUNCE = 1.0 / 16.0;
    /** Wall taps smaller than this are no tap at all. */
    private static final double SMALLEST_WALL_BOUNCE = 0.005;
    /** Floors with a friction above this (ice 0.98, blue ice 0.989, modded ice) let blocks slide. */
    private static final double SLIPPERY_FRICTION = 0.9;
    /** About how far a heavy block may still slide on ice once it is on the ground. */
    static final double HEAVY_MAX_SLIDE = 0.5;
    /** Vanilla's ground-grip multiplier for anything walking, used so floors feel the same as for mobs. */
    private static final double GROUND_GRIP = 0.91;
    /** Vanilla's falling-block air drag, applied at the end of every tick. */
    static final double AIR_DRAG = 0.98;
    /** How far around itself a stuck block looks for somewhere to land. */
    private static final int SEARCH_RADIUS = 2;
    /** How close to a block face counts as touching it (for honey and slime walls). */
    private static final double TOUCH_MARGIN = 0.05;
    /**
     * Vanilla drops a falling block that has been "in the air" for 600 ticks. While a thrown block
     * slides and hops it never counts as landed, so its timer is held here instead.
     */
    private static final int HELD_TIME = 100;
    /** After this many ticks (15 s) a thrown block stops being held and vanilla drops it as an item. */
    static final int FLIGHT_LIMIT = 300;
    /** Vanilla drops a falling block once its time passes 600. */
    private static final int VANILLA_DROP_TIME = 601;
    /** Slowest settle slide (blocks per tick), unless the spot's centre is even closer. */
    static final double SETTLE_MIN_SPEED = 0.1;
    /** Fastest settle slide (blocks per tick). */
    static final double SETTLE_MAX_SPEED = 0.2;
    /** Settle slide speed per block still to go, between the two limits above. */
    private static final double SETTLE_GAIN = 0.25;
    /** Moving less than this (blocks) in a tick of settle slide counts as no progress. */
    static final double NO_PROGRESS = 0.01;
    /** Ticks in a row with no progress before a light block hops (a heavy one picks again). */
    static final int STUCK_TICKS = 3;
    /** Upward speed of the small hop over a level or lower spot, and up onto a step. */
    static final double HOP = 0.32;
    static final double STEP_HOP = 0.45;
    /** How high a hop must rise to get onto a step (a full block). */
    static final double STEP_HEIGHT = 1.0;
    /** Vanilla's falling-block gravity per tick. */
    static final double GRAVITY = 0.04;
    /** What a block that is settle-sliding gets instead of the wall-tap rule: nothing. */
    private static final WallStep NO_WALL_STEP = new WallStep(false, false);

    private Settle() {}

    /**
     * What one blocked direction does: {@code speed} is the new speed on that axis, {@code kicks}
     * says it was a real full (slime) bounce, which gets a {@link Jitter} kick, and {@code wallTap}
     * says it was an ordinary wall hit, so sideways speed is dropped next tick.
     */
    record AxisHit(double speed, boolean kicks, boolean wallTap) {}

    /** Whether this tick drops all sideways speed, and whether the next one should. */
    record WallStep(boolean zeroNow, boolean zeroNext) {}

    /**
     * Which rule a tick after the move starts with, in order: a shattering block is left to vanilla's
     * landing, a sticky hit stops dead and places, anything else runs the bounce, wall-tap, floor,
     * ice and settle-slide rules ({@link #NORMAL}).
     */
    enum Impact { SHATTER, STICK, NORMAL }

    /**
     * Runs right after vanilla moves the block each tick. {@code before} is the motion it tried to
     * move with, so bounces can send that speed back the way it came.
     */
    public static void afterMove(FallingBlockEntity block, Vec3 before) {
        if (!(block.level() instanceof ServerLevel level) || block.isRemoved()) {
            return;
        }
        Throwables.Kind kind = kindOf(block);
        block.time = heldTime(block.tickCount, block.time);
        boolean collided = block.horizontalCollision || block.verticalCollision;
        boolean thrownIsHoney = Throwables.sticky(block.getBlockState().getBlock());
        // Only a real collision this tick counts as hitting honey, never just flying past it.
        boolean touchedHoney = collided && !kind.shatters()
                && touching(level, block, state -> Throwables.sticky(state.getBlock()));
        Impact impact = impact(kind.shatters(), thrownIsHoney, touchedHoney, collided);
        if (impact == Impact.SHATTER) {
            return;
        }
        if (impact == Impact.STICK && stick(level, block)) {
            return;
        }
        // Not sticky, or the cell can't take it: the normal rules.

        Throwables.Weight weight = kind.weight();
        Vec3 after = block.getDeltaMovement();
        double x = after.x;
        double y = after.y;
        double z = after.z;
        boolean kicks = false;
        boolean wallTap = false;
        boolean changed = false;

        if (block.verticalCollisionBelow && before.y < 0) {
            AxisHit hit = axisHit(before.y, bounciness(level, block, kind, Direction.DOWN), weight, false);
            y = hit.speed();
            kicks = hit.kicks();
        } else if (block.verticalCollision && !block.verticalCollisionBelow && before.y > 0) {
            AxisHit hit = axisHit(before.y, bounciness(level, block, kind, Direction.UP), weight, false);
            y = hit.speed();
            kicks = hit.kicks();
        }
        ThrownState state = stateOf(block);
        if (kicks) {
            // A real slime bounce: it is flying again, so whatever spot it was settling toward is forgotten.
            state.clearSettle();
        }
        // While settle-sliding, walls only stop it (vanilla's own collision); no tap, no zeroing after.
        boolean settling = state.settling();
        if (block.horizontalCollision && !settling) {
            if (after.x == 0 && before.x != 0) {
                AxisHit hit = axisHit(before.x, bounciness(level, block, kind, side(Direction.Axis.X, before.x)), weight, true);
                x = hit.speed();
                kicks |= hit.kicks();
                wallTap |= hit.wallTap();
                changed = true;
            }
            if (after.z == 0 && before.z != 0) {
                AxisHit hit = axisHit(before.z, bounciness(level, block, kind, side(Direction.Axis.Z, before.z)), weight, true);
                z = hit.speed();
                kicks |= hit.kicks();
                wallTap |= hit.wallTap();
                changed = true;
            }
            if (kicks) {
                state.clearSettle();
            }
        }
        // Only a real slime bounce gets a fresh tiny sideways kick, so even a straight drop comes off at an angle.
        Jitter.Flat kick = Jitter.bounceKick(kicks, block.getRandom());
        x += kick.x();
        z += kick.z();

        WallStep step = settling ? NO_WALL_STEP : wallStep(state.wallBounced(), wallTap);
        state.setWallBounced(step.zeroNext());
        if (step.zeroNow()) {
            // Tapped a wall last tick and has moved back off it: now straight down.
            x = 0.0;
            z = 0.0;
            changed = true;
        } else if (floorRule(settling, wallTap, block.onGround(), y)) {
            double friction = floorFriction(level, block);
            double speed = Math.sqrt(x * x + z * z);
            double kept = groundSpeed(speed, friction, kind.weight());
            x = speed > 0 ? x * kept / speed : 0.0;
            z = speed > 0 ? z * kept / speed : 0.0;
            // A block sliding on ice drifts a little off its line; a stopping one is left to stop.
            if (kept > STOPPED_SPEED) {
                Jitter.Flat turned = Jitter.rotate(x, z, block.getRandom(), Jitter.MAX_ANGLE);
                x = turned.x();
                z = turned.z();
            }
        }
        block.setDeltaMovement(x, y, z);
        if (kicks || changed) {
            tellPlayers(block);
        }
    }

    /**
     * The first rule this tick: shatter, then sticky honey, before every bounce, wall tap, floor,
     * ice, jitter or settle-slide rule.
     */
    static Impact impact(boolean shatters, boolean thrownIsHoney, boolean touchedHoney, boolean collided) {
        if (shatters) {
            return Impact.SHATTER;
        }
        return sticks(thrownIsHoney, touchedHoney, collided) ? Impact.STICK : Impact.NORMAL;
    }

    /**
     * Whether it sticks this tick: only on a real collision (a wall, ceiling or floor, slime too),
     * and only if the thrown block is honey or what it hit (on any face) is honey.
     */
    static boolean sticks(boolean thrownIsHoney, boolean touchedHoney, boolean collided) {
        return collided && (thrownIsHoney || touchedHoney);
    }

    /**
     * Wraps vanilla's "has it landed?" check. Answering true hands the block to vanilla, which places
     * it (or, for shattering blocks, breaks it). Answering false keeps it moving.
     */
    public static boolean readyToLand(FallingBlockEntity block, boolean vanillaOnGround, boolean dropCancelled) {
        if (!vanillaOnGround || !(block.level() instanceof ServerLevel level)) {
            return vanillaOnGround;
        }
        Throwables.Kind kind = kindOf(block);
        if (kind.shatters() || dropCancelled) {
            ThrowLight.release(stateOf(block));
            // A spike breaks on landing; an anvil that vanilla already wore out disappears. Both vanilla.
            return true;
        }
        ThrownState state = stateOf(block);
        Vec3 motion = block.getDeltaMovement();
        // A settle slide is a deliberate roll: on ice too it places the moment its cell holds it.
        boolean slippery = !state.settling() && slippery(floorFriction(level, block));
        double sideways = motion.horizontalDistance();
        if (!mayStop(slippery, motion.y, sideways)) {
            return false;
        }
        // Take its own light out of the way before asking whether it can be placed here.
        // If it moves on instead, the end-of-tick follow puts the light back.
        ThrowLight.release(state);
        BlockPos here = block.blockPosition();
        if (placeNow(slippery, canPlace(level, block.getBlockState(), here), motion.y, sideways)) {
            state.clearSettle();
            return true;
        }
        if (settleToward(level, block, state, here, kind.weight())) {
            return false;
        }
        // No spot nearby: hand it to vanilla, which places it or drops it as an item.
        state.clearSettle();
        return true;
    }

    /**
     * Whether a block on the ground is done moving: never while it still goes up (a slime bounce),
     * on ice only once it has stopped, on any other floor straight away.
     */
    static boolean mayStop(boolean slippery, double motionY, double horizontalSpeed) {
        return motionY <= 0 && (!slippery || horizontalSpeed <= STOPPED_SPEED);
    }

    /** Place it right now: it is done moving and this spot holds it. Otherwise it looks for a spot. */
    static boolean placeNow(boolean slippery, boolean canPlace, double motionY, double horizontalSpeed) {
        return canPlace && mayStop(slippery, motionY, horizontalSpeed);
    }

    /**
     * What a hit does to the speed on one axis. With a full (slime) share it bounces back with that
     * share; otherwise a wall gives the tiny {@link #wallBack} tap and a floor or ceiling stops it.
     */
    static AxisHit axisHit(double speed, double share, Throwables.Weight weight, boolean wall) {
        if (!weight.heavy() && share > 0.0) {
            double back = bounceBack(speed, share);
            return new AxisHit(back, back != 0.0, false);
        }
        if (wall) {
            return new AxisHit(wallBack(speed, wallCap(weight)), false, true);
        }
        return new AxisHit(0.0, false, false);
    }

    /**
     * The tiny bounce off an ordinary wall: a fifth of the speed, back the way it came, at most
     * {@code cap} (see {@link #wallCap}). It lasts one tick, so this is also how far it moves back.
     * Below {@link #SMALLEST_WALL_BOUNCE} it is none at all.
     */
    static double wallBack(double speed, double cap) {
        double back = Math.min(cap, Math.abs(speed) * WALL_SHARE);
        return back < SMALLEST_WALL_BOUNCE ? 0.0 : -Math.signum(speed) * back;
    }

    /**
     * The most a wall tap sends a block back: {@link #WALL_BOUNCE} up to {@link Throwables.Weight#NORMAL}
     * (sand, gravel), then evenly down to {@link #HEAVY_WALL_BOUNCE} at {@link Throwables.Weight#HEAVY} (anvil).
     */
    static double wallCap(Throwables.Weight weight) {
        return Throwables.lerp(WALL_BOUNCE, HEAVY_WALL_BOUNCE, weight.hardShare());
    }

    /**
     * Share of the old hop speed a block of this weight hops with: 1 for the lightest (sand), down
     * evenly to 0 at {@link Throwables.Weight#HEAVY}, which never hops anyway.
     */
    static double hopScale(Throwables.Weight weight) {
        return Math.clamp((Throwables.Weight.HEAVY.value() - weight.value()) / 2.0, 0.0, 1.0);
    }

    /** Upward speed of a hop: the step hop when the spot is higher, else the small hop, scaled by weight. */
    static double hopSpeed(boolean stepUp, Throwables.Weight weight) {
        return (stepUp ? STEP_HOP : HOP) * hopScale(weight);
    }

    /**
     * How high a falling block launched upward at {@code speed} rises, with vanilla's falling-block
     * physics (gravity first, then the move, then air drag, every tick).
     */
    static double rise(double speed) {
        double height = 0.0;
        double v = speed;
        for (int tick = 0; tick < 200; tick++) {
            v -= GRAVITY;
            if (v <= 0.0) {
                break;
            }
            height += v;
            v *= AIR_DRAG;
        }
        return height;
    }

    /**
     * Whether its step hop gets it onto a step, so it may pick a spot one block up. Heavy blocks
     * never hop; blocks so heavy their scaled hop can't clear a block only look level or lower.
     */
    static boolean climbs(Throwables.Weight weight) {
        return !weight.heavy() && rise(hopSpeed(true, weight)) >= STEP_HEIGHT;
    }

    /**
     * After a wall tap the block moves back for one tick, then drops all sideways speed. A new tap
     * on that tick starts over (one more tick back, then zero).
     */
    static WallStep wallStep(boolean tappedLastTick, boolean tappedNow) {
        return new WallStep(tappedLastTick && !tappedNow, tappedNow);
    }

    /**
     * Whether the floor rule (stop dead off ice, grip on ice) runs this tick: on the ground and not
     * going up, not on the tick of a wall tap, and never while it is settle-sliding.
     */
    static boolean floorRule(boolean settling, boolean wallTap, boolean onGround, double motionY) {
        return !settling && !wallTap && onGround && motionY <= 0;
    }

    /**
     * One tick of settle slide from (fromX, fromZ) toward the spot's centre: straight at it, a speed
     * of a quarter of the distance between {@link #SETTLE_MIN_SPEED} and {@link #SETTLE_MAX_SPEED},
     * but never more than the distance left, so it can't overshoot. Zero once it is there.
     */
    static Jitter.Flat settleStep(double fromX, double fromZ, double targetX, double targetZ) {
        double dx = targetX - fromX;
        double dz = targetZ - fromZ;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 1.0E-4) {
            return Jitter.Flat.ZERO;
        }
        double speed = Math.min(distance, Math.clamp(distance * SETTLE_GAIN, SETTLE_MIN_SPEED, SETTLE_MAX_SPEED));
        return new Jitter.Flat(dx * speed / distance, dz * speed / distance);
    }

    /** Ticks in a row without progress: one more if it moved less than {@link #NO_PROGRESS}, else back to 0. */
    static int progressTicks(int stuckTicks, double moved) {
        return moved < NO_PROGRESS ? stuckTicks + 1 : 0;
    }

    /**
     * A light block hops instead of sliding only when it can't slide there: the spot is a step up,
     * or it has made no progress for {@link #STUCK_TICKS} ticks. Heavy blocks never hop.
     */
    static boolean mustHop(int targetY, int hereY, int stuckTicks, boolean heavy) {
        return !heavy && (targetY > hereY || stuckTicks >= STUCK_TICKS);
    }

    /**
     * Keep heading for the remembered spot (no new pick, so no ping-pong) while it still holds the
     * block and is within reach. A heavy block that is stuck can't hop, so it picks again instead.
     */
    static boolean keepTarget(boolean hasTarget, boolean stillPlaceable, boolean inReach, int stuckTicks,
                              boolean heavy) {
        return hasTarget && stillPlaceable && inReach && !(heavy && stuckTicks >= STUCK_TICKS);
    }

    /**
     * Whether a spot this far from the block's cell is one the search could have picked from here;
     * {@code climbs} is {@link #climbs} (false: only level or one step down).
     */
    static boolean inReach(int dx, int dy, int dz, boolean climbs) {
        boolean level = climbs ? Math.abs(dy) <= 1 : dy == 0 || dy == -1;
        return level && Math.abs(dx) <= SEARCH_RADIUS && Math.abs(dz) <= SEARCH_RADIUS && (dx != 0 || dz != 0);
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
     * The block's in-air timer after this tick: held below vanilla's drop time while it settles,
     * then pushed past it once the flight limit is reached so vanilla drops it.
     */
    static int heldTime(int tickCount, int time) {
        return tickCount >= FLIGHT_LIMIT ? VANILLA_DROP_TIME : Math.min(time, HELD_TIME);
    }

    /**
     * Share of speed kept in a full bounce: the bouncier of the surface and the block itself (only
     * slime is above 0); heavy never full-bounce. 0 means an ordinary hit.
     */
    static double bounceShare(boolean heavy, double surface, double own) {
        return heavy ? 0.0 : Math.max(surface, own);
    }

    /** The same checks vanilla makes before placing a landed falling block. */
    static boolean canPlace(ServerLevel level, BlockState state, BlockPos pos) {
        boolean wouldKeepFalling = FallingBlock.isFree(level.getBlockState(pos.below()));
        return placeable(canReplace(level, pos), wouldKeepFalling, state.canSurvive(level, pos));
    }

    /** A landing spot: free to take, something under it, and the block survives there. */
    static boolean placeable(boolean replaceable, boolean wouldKeepFalling, boolean survives) {
        return replaceable && !wouldKeepFalling && survives;
    }

    /**
     * A sticky spot: free to take and the block survives there. Nothing needs to be under it, since
     * a stuck block may hang on a wall or under a ceiling.
     */
    static boolean stickyPlaceable(boolean replaceable, boolean survives) {
        return replaceable && survives;
    }

    /** Whether a landing block may take this cell (vanilla's replaceable check, never a moving piston). */
    private static boolean canReplace(ServerLevel level, BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        return !current.is(Blocks.MOVING_PISTON) && current.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
    }

    /**
     * Speed kept per tick sliding on ice: the floor's own slipperiness (ice, blue ice, modded
     * blocks...) with vanilla's walking grip, made grippier by weight.
     */
    static double grip(double floorSlipperiness, Throwables.Weight weight) {
        double loss = (1.0 - floorSlipperiness * GROUND_GRIP) * Math.sqrt(weight.value());
        return Math.clamp(1.0 - loss, 0.0, 0.99);
    }

    /** A full bounce: reverses a speed and keeps {@code share} of it; tiny bounces become a full stop. */
    static double bounceBack(double speed, double share) {
        double back = -speed * share;
        return Math.abs(back) < SMALLEST_BOUNCE ? 0.0 : back;
    }

    /** The friction of the block it is standing on (vanilla's "slipperiness"). */
    private static double floorFriction(ServerLevel level, FallingBlockEntity block) {
        Block floor = level.getBlockState(block.getBlockPosBelowThatAffectsMyMovement()).getBlock();
        return floor.getFriction();
    }

    /**
     * The full-bounce share off whatever it hit on one side: slime's if a slime block touches that
     * face or the thrown block is slime, else 0 (an ordinary hit). Heavy blocks never full-bounce.
     */
    private static double bounciness(ServerLevel level, FallingBlockEntity block, Throwables.Kind kind, Direction side) {
        if (kind.weight().heavy()) {
            return 0.0;
        }
        double own = Throwables.ownBounce(block.getBlockState().getBlock());
        AABB box = block.getBoundingBox();
        AABB face = switch (side) {
            case DOWN -> new AABB(box.minX, box.minY - TOUCH_MARGIN, box.minZ, box.maxX, box.minY, box.maxZ);
            case UP -> new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + TOUCH_MARGIN, box.maxZ);
            case WEST -> new AABB(box.minX - TOUCH_MARGIN, box.minY, box.minZ, box.minX, box.maxY, box.maxZ);
            case EAST -> new AABB(box.maxX, box.minY, box.minZ, box.maxX + TOUCH_MARGIN, box.maxY, box.maxZ);
            case NORTH -> new AABB(box.minX, box.minY, box.minZ - TOUCH_MARGIN, box.maxX, box.maxY, box.minZ);
            case SOUTH -> new AABB(box.minX, box.minY, box.maxZ, box.maxX, box.maxY, box.maxZ + TOUCH_MARGIN);
        };
        double bounciest = 0.0;
        for (BlockPos pos : BlockPos.betweenClosed(face)) {
            BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty()) {
                bounciest = Math.max(bounciest, Throwables.bounce(state.getBlock()));
            }
        }
        return bounceShare(false, bounciest, own);
    }

    private static Direction side(Direction.Axis axis, double speed) {
        return Direction.fromAxisAndDirection(axis,
                speed > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }

    /**
     * Stops it dead and places it in the cell it is in, the way vanilla does when a falling block
     * lands, even with nothing under it ({@link #stickyPlaceable}). Honey stays put; a gravity block
     * (sand stuck to a honey wall) then falls as a vanilla falling block. False if the cell can't
     * take it, so the normal rules carry on.
     */
    private static boolean stick(ServerLevel level, FallingBlockEntity block) {
        BlockPos pos = block.blockPosition();
        // Take its own light out of the cell first; if it carries on, the end-of-tick follow puts it back.
        ThrowLight.release(stateOf(block));
        BlockState current = level.getBlockState(pos);
        BlockState state = block.getBlockState();
        if (!stickyPlaceable(canReplace(level, pos), state.canSurvive(level, pos))
                || !level.setBlockAndUpdate(pos, state)) {
            return false;
        }
        block.discard();
        if (state.getBlock() instanceof Fallable fallable) {
            fallable.onLand(level, pos, state, current, block);
        }
        return true;
    }

    /**
     * One tick of heading for a spot that holds the block, picked once and remembered; false if there
     * is none within reach. It slides (y 0, just gravity) unless {@link #mustHop} says hop.
     */
    private static boolean settleToward(ServerLevel level, FallingBlockEntity block, ThrownState state,
                                        BlockPos here, Throwables.Weight weight) {
        boolean heavy = weight.heavy();
        boolean climbs = climbs(weight);
        Vec3 from = block.position();
        int stuck = progressTicks(state.stuckTicks(), state.settleMoved(from.x, from.z));
        BlockPos target = state.settleTarget();
        boolean keep = target != null && keepTarget(true, canPlace(level, block.getBlockState(), target),
                inReach(target.getX() - here.getX(), target.getY() - here.getY(), target.getZ() - here.getZ(), climbs),
                stuck, heavy);
        if (!keep) {
            target = nearestPlaceable(level, block.getBlockState(), here, climbs, block.getRandom());
            if (target == null) {
                return false;
            }
            stuck = 0;
        }
        Vec3 to = Vec3.atBottomCenterOf(target);
        if (mustHop(target.getY(), here.getY(), stuck, heavy)) {
            // The small hop (lower the heavier it is), aimed a touch off the line; then back to sliding.
            Vec3 direction = new Vec3(to.x - from.x, 0, to.z - from.z);
            double distance = direction.length();
            Vec3 sideways = distance < 1.0E-4 ? Vec3.ZERO
                    : direction.scale(Math.clamp(distance * 0.12, 0.1, 0.3) / distance);
            Jitter.Flat push = Jitter.rotate(sideways.x, sideways.z, block.getRandom(), Jitter.MAX_ANGLE);
            block.setDeltaMovement(push.x(), hopSpeed(target.getY() > here.getY(), weight), push.z());
            stuck = 0;
        } else {
            Jitter.Flat step = settleStep(from.x, from.z, to.x, to.z);
            if (stuck > 0) {
                // Barely moved last tick: a tiny turn to work it off whatever it is caught on.
                step = Jitter.rotate(step.x(), step.z(), block.getRandom(), Jitter.MAX_ANGLE);
            }
            block.setDeltaMovement(step.x(), 0.0, step.z());
        }
        state.settle(target, from.x, from.z, stuck);
        tellPlayers(block);
        return true;
    }

    /** The nearest cell that would hold the block; ties are picked at random so piles spread out. */
    private static BlockPos nearestPlaceable(ServerLevel level, BlockState state, BlockPos here, boolean climbs,
                                             RandomSource rng) {
        List<BlockPos> best = new ArrayList<>();
        double bestDistance = Double.MAX_VALUE;
        // A block that can't climb (heavy, or too heavy to hop onto a step) only looks level or one step down.
        for (int dy : climbs ? new int[] {0, 1, -1} : new int[] {0, -1}) {
            for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
                for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos candidate = here.offset(dx, dy, dz);
                    double distance = dx * dx + dz * dz + Math.abs(dy) * 0.5;
                    if (distance > bestDistance || !canPlace(level, state, candidate)) {
                        continue;
                    }
                    if (distance < bestDistance) {
                        best.clear();
                        bestDistance = distance;
                    }
                    best.add(candidate);
                }
            }
        }
        return Jitter.pick(best, rng);
    }

    private static boolean touching(ServerLevel level, FallingBlockEntity block, Predicate<BlockState> test) {
        return anyBlock(level, block.getBoundingBox().inflate(TOUCH_MARGIN), test);
    }

    private static boolean anyBlock(ServerLevel level, AABB area, Predicate<BlockState> test) {
        for (BlockPos pos : BlockPos.betweenClosed(area)) {
            if (test.test(level.getBlockState(pos))) {
                return true;
            }
        }
        return false;
    }

    /** push(0, 0, 0) changes nothing but marks the new motion to be sent to watching players. */
    private static void tellPlayers(FallingBlockEntity block) {
        block.push(0.0, 0.0, 0.0);
    }

    private static ThrownState stateOf(FallingBlockEntity block) {
        return ((ThrownEntity) block).throwableBlocks$thrown();
    }

    private static Throwables.Kind kindOf(FallingBlockEntity block) {
        Throwables.Kind kind = Throwables.throwable(block.getBlockState().getBlock());
        return kind != null ? kind : Throwables.Kind.of(block.getBlockState().getBlock());
    }
}
