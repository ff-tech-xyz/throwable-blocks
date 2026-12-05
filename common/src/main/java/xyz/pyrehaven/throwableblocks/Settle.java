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
 *   (1/16 for heavy), then on the next tick all sideways speed is dropped and it falls straight
 *   down the wall.</li>
 *   <li><b>Ceilings and floors</b> (anything else): no bounce. On the floor it only slides on ice
 *   (friction above 0.9), with grip by weight and heavy blocks cut to about half a block; on any
 *   other floor it stops dead.</li>
 *   <li><b>Placing:</b> as soon as it is on a non-icy floor where it can be placed, it is placed;
 *   on ice it waits until it has stopped. If it can't be placed where it is (a torch, a slab, an
 *   edge), it moves toward the nearest spot that works (light blocks hop, heavy ones slide); if
 *   there is none, vanilla places or drops it.</li>
 * </ul>
 * After {@link #FLIGHT_LIMIT} ticks it stops trying and vanilla drops it as an item.
 *
 * <p>Slime bounces, ice slides and the nearest-spot search carry a tiny random variation
 * ({@link Jitter}, about 1/16 block) so piles spread out; wall taps and floor landings don't.
 *
 * <p>Also: touching a sticky block (honey) places it right there, and blocks set to shatter break
 * on their first landing like a falling stalactite. Damage stays vanilla's: every landing runs
 * vanilla's own falling-block damage. Server side only.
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
    /** Most a wall tap sends a heavy block back: one pixel. */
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
     * Runs right after vanilla moves the block each tick. {@code before} is the motion it tried to
     * move with, so bounces can send that speed back the way it came.
     */
    public static void afterMove(FallingBlockEntity block, Vec3 before) {
        if (!(block.level() instanceof ServerLevel level) || block.isRemoved()) {
            return;
        }
        Throwables.Kind kind = kindOf(block);
        block.time = heldTime(block.tickCount, block.time);
        if (kind.shatters()) {
            return;
        }
        boolean touched = block.horizontalCollision || block.verticalCollision;
        if (touched && touching(level, block, state -> Throwables.sticky(state.getBlock()))
                && stick(level, block)) {
            return;
        }

        boolean heavy = kind.weight().heavy();
        Vec3 after = block.getDeltaMovement();
        double x = after.x;
        double y = after.y;
        double z = after.z;
        boolean kicks = false;
        boolean wallTap = false;
        boolean changed = false;

        if (block.verticalCollisionBelow && before.y < 0) {
            AxisHit hit = axisHit(before.y, bounciness(level, block, kind, Direction.DOWN), heavy, false);
            y = hit.speed();
            kicks = hit.kicks();
        } else if (block.verticalCollision && !block.verticalCollisionBelow && before.y > 0) {
            AxisHit hit = axisHit(before.y, bounciness(level, block, kind, Direction.UP), heavy, false);
            y = hit.speed();
            kicks = hit.kicks();
        }
        if (block.horizontalCollision) {
            if (after.x == 0 && before.x != 0) {
                AxisHit hit = axisHit(before.x, bounciness(level, block, kind, side(Direction.Axis.X, before.x)), heavy, true);
                x = hit.speed();
                kicks |= hit.kicks();
                wallTap |= hit.wallTap();
                changed = true;
            }
            if (after.z == 0 && before.z != 0) {
                AxisHit hit = axisHit(before.z, bounciness(level, block, kind, side(Direction.Axis.Z, before.z)), heavy, true);
                z = hit.speed();
                kicks |= hit.kicks();
                wallTap |= hit.wallTap();
                changed = true;
            }
        }
        // Only a real slime bounce gets a fresh tiny sideways kick, so even a straight drop comes off at an angle.
        Jitter.Flat kick = Jitter.bounceKick(kicks, block.getRandom());
        x += kick.x();
        z += kick.z();

        ThrownState state = stateOf(block);
        WallStep step = wallStep(state.wallBounced(), wallTap);
        state.setWallBounced(step.zeroNext());
        if (step.zeroNow()) {
            // Tapped a wall last tick and has moved back off it: now straight down.
            x = 0.0;
            z = 0.0;
            changed = true;
        } else if (!wallTap && block.onGround() && y <= 0) {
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
        Vec3 motion = block.getDeltaMovement();
        boolean slippery = slippery(floorFriction(level, block));
        double sideways = motion.horizontalDistance();
        if (!mayStop(slippery, motion.y, sideways)) {
            return false;
        }
        // Take its own light out of the way before asking whether it can be placed here.
        // If it moves on instead, the end-of-tick follow puts the light back.
        ThrowLight.release(stateOf(block));
        BlockPos here = block.blockPosition();
        if (placeNow(slippery, canPlace(level, block.getBlockState(), here), motion.y, sideways)) {
            return true;
        }
        // No spot nearby: hand it to vanilla, which places it or drops it as an item.
        return !moveTowardSpace(level, block, here, kind.weight().heavy());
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
    static AxisHit axisHit(double speed, double share, boolean heavy, boolean wall) {
        if (!heavy && share > 0.0) {
            double back = bounceBack(speed, share);
            return new AxisHit(back, back != 0.0, false);
        }
        if (wall) {
            return new AxisHit(wallBack(speed, heavy), false, true);
        }
        return new AxisHit(0.0, false, false);
    }

    /**
     * The tiny bounce off an ordinary wall: a fifth of the speed, back the way it came, at most
     * {@link #WALL_BOUNCE} ({@link #HEAVY_WALL_BOUNCE} for heavy). It lasts one tick, so this is
     * also how far it moves back. Below {@link #SMALLEST_WALL_BOUNCE} it is none at all.
     */
    static double wallBack(double speed, boolean heavy) {
        double back = Math.min(heavy ? HEAVY_WALL_BOUNCE : WALL_BOUNCE, Math.abs(speed) * WALL_SHARE);
        return back < SMALLEST_WALL_BOUNCE ? 0.0 : -Math.signum(speed) * back;
    }

    /**
     * After a wall tap the block moves back for one tick, then drops all sideways speed. A new tap
     * on that tick starts over (one more tick back, then zero).
     */
    static WallStep wallStep(boolean tappedLastTick, boolean tappedNow) {
        return new WallStep(tappedLastTick && !tappedNow, tappedNow);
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
        return canReplace(level, pos) && !wouldKeepFalling && state.canSurvive(level, pos);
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
     * Places the block where it is, the way vanilla does when it lands; sand stuck to a honey wall
     * then falls as normal. False if that spot is taken, so the block just carries on.
     */
    private static boolean stick(ServerLevel level, FallingBlockEntity block) {
        BlockPos pos = block.blockPosition();
        ThrowLight.release(stateOf(block));
        BlockState current = level.getBlockState(pos);
        BlockState state = block.getBlockState();
        if (!canReplace(level, pos) || !level.setBlockAndUpdate(pos, state)) {
            return false;
        }
        block.discard();
        if (state.getBlock() instanceof Fallable fallable) {
            fallable.onLand(level, pos, state, current, block);
        }
        return true;
    }

    /**
     * Moves the block toward the nearest spot within reach that would hold it; false if there is none.
     * Light blocks hop (and can hop up a step); heavy blocks slide along the ground (or off an edge).
     */
    private static boolean moveTowardSpace(ServerLevel level, FallingBlockEntity block, BlockPos here, boolean heavy) {
        BlockPos target = nearestPlaceable(level, block.getBlockState(), here, heavy, block.getRandom());
        if (target == null) {
            return false;
        }
        Vec3 from = block.position();
        Vec3 to = Vec3.atBottomCenterOf(target);
        Vec3 direction = new Vec3(to.x - from.x, 0, to.z - from.z);
        double up = heavy ? 0.0 : target.getY() > here.getY() ? 0.45 : 0.32;
        double distance = direction.length();
        Vec3 sideways = distance < 1.0E-4 ? Vec3.ZERO : direction.scale(Math.clamp(distance * 0.12, 0.1, 0.3) / distance);
        // Aim a touch off the line, like a slide, so stuck blocks don't all retrace the same path.
        Jitter.Flat push = Jitter.rotate(sideways.x, sideways.z, block.getRandom(), Jitter.MAX_ANGLE);
        block.setDeltaMovement(push.x(), up, push.z());
        tellPlayers(block);
        return true;
    }

    /** The nearest cell that would hold the block; ties are picked at random so piles spread out. */
    private static BlockPos nearestPlaceable(ServerLevel level, BlockState state, BlockPos here, boolean heavy,
                                             RandomSource rng) {
        List<BlockPos> best = new ArrayList<>();
        double bestDistance = Double.MAX_VALUE;
        // A heavy block can't climb, so it only looks level with itself or one step down.
        for (int dy : heavy ? new int[] {0, -1} : new int[] {0, 1, -1}) {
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
        return kind != null ? kind : Throwables.Kind.plain(Throwables.Weight.LIGHT);
    }
}
