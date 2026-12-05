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
 * the ground, and breaks it if that exact spot won't hold it. A thrown block instead bounces off
 * what it hits (as bouncy as the block it hit, the same maths as slime), slides along the ground
 * (further on slippery blocks), and only lets vanilla place it once it has stopped somewhere it
 * can. If it stops somewhere it can't (a torch, a slab, an edge), it moves toward the nearest spot
 * that works (light blocks hop, heavy ones slide); if there is none, vanilla places or drops it.
 * After {@link #FLIGHT_LIMIT} ticks it stops trying and vanilla drops it as an item.
 *
 * <p>Bounces and slides carry a tiny random variation ({@link Jitter}, about 1/16 block) so piles
 * spread out instead of locking up; a block that has stopped is never pushed again.
 *
 * <p>Exceptions: heavy blocks never bounce, a thrown slime block bounces off anything, touching a sticky block (honey) places it right there,
 * and blocks set to shatter break on their first landing like a falling stalactite. Damage stays
 * vanilla's: every landing runs vanilla's own falling-block damage. Server side only.
 */
public final class Settle {
    /** Below this speed (blocks per tick) a block counts as stopped. */
    private static final double STOPPED_SPEED = 0.02;
    /** Bounces weaker than this die out instead of jittering forever. */
    private static final double SMALLEST_BOUNCE = 0.06;
    /** Vanilla's ground-grip multiplier for anything walking, used so floors feel the same as for mobs. */
    private static final double GROUND_GRIP = 0.91;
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

        Vec3 after = block.getDeltaMovement();
        double x = after.x;
        double y = after.y;
        double z = after.z;
        boolean bounced = false;

        if (block.verticalCollisionBelow && before.y < 0) {
            y = bounceBack(before.y, bounciness(level, block, kind, Direction.DOWN));
            bounced = y != 0;
        } else if (block.verticalCollision && !block.verticalCollisionBelow && before.y > 0) {
            y = bounceBack(before.y, bounciness(level, block, kind, Direction.UP));
            bounced = y != 0;
        }
        if (block.horizontalCollision) {
            if (after.x == 0 && before.x != 0) {
                x = bounceBack(before.x, bounciness(level, block, kind, side(Direction.Axis.X, before.x)));
                bounced |= x != 0;
            }
            if (after.z == 0 && before.z != 0) {
                z = bounceBack(before.z, bounciness(level, block, kind, side(Direction.Axis.Z, before.z)));
                bounced |= z != 0;
            }
        }
        // Every real bounce gets a fresh tiny sideways kick, so even a straight drop comes off at an angle.
        Jitter.Flat kick = Jitter.bounceKick(bounced, block.getRandom());
        x += kick.x();
        z += kick.z();
        if (block.onGround() && y <= 0) {
            double grip = grip(level, block, kind.weight());
            x *= grip;
            z *= grip;
            // A sliding block drifts a little off its line; a stopping one is left to stop.
            if (Math.sqrt(x * x + z * z) > STOPPED_SPEED) {
                Jitter.Flat turned = Jitter.rotate(x, z, block.getRandom(), Jitter.MAX_ANGLE);
                x = turned.x();
                z = turned.z();
            }
        }
        block.setDeltaMovement(x, y, z);
        if (bounced) {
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
        if (motion.horizontalDistance() > STOPPED_SPEED || motion.y > 0) {
            return false;
        }
        // Stopped: take its own light out of the way before asking whether it can be placed here.
        // If it hops on instead, the end-of-tick follow puts the light back.
        ThrowLight.release(stateOf(block));
        BlockPos here = block.blockPosition();
        if (canPlace(level, block.getBlockState(), here)) {
            return true;
        }
        // No spot nearby: hand it to vanilla, which places it or drops it as an item.
        return !moveTowardSpace(level, block, here, kind.weight().heavy());
    }

    /**
     * The block's in-air timer after this tick: held below vanilla's drop time while it settles,
     * then pushed past it once the flight limit is reached so vanilla drops it.
     */
    static int heldTime(int tickCount, int time) {
        return tickCount >= FLIGHT_LIMIT ? VANILLA_DROP_TIME : Math.min(time, HELD_TIME);
    }

    /** Share of speed kept when bouncing: the bouncier of the surface and the block itself; heavy never bounce. */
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
     * Speed kept per tick on the ground: the floor's own slipperiness (ice, blue ice, modded
     * blocks...) with vanilla's walking grip, made grippier by weight.
     */
    static double grip(double floorSlipperiness, Throwables.Weight weight) {
        double loss = (1.0 - floorSlipperiness * GROUND_GRIP) * Math.sqrt(weight.value());
        return Math.clamp(1.0 - loss, 0.0, 0.99);
    }

    /** Reverses a speed and keeps {@code share} of it; tiny bounces become a full stop. */
    static double bounceBack(double speed, double share) {
        double back = -speed * share;
        return Math.abs(back) < SMALLEST_BOUNCE ? 0.0 : back;
    }

    private static double grip(ServerLevel level, FallingBlockEntity block, Throwables.Weight weight) {
        Block floor = level.getBlockState(block.getBlockPosBelowThatAffectsMyMovement()).getBlock();
        return grip(floor.getFriction(), weight);
    }

    /**
     * How much speed a block keeps bouncing off whatever it hit on one side: the bounciest block
     * touching that face (the same maths as slime), or the block's own if it is slime. Heavy blocks never bounce.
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
