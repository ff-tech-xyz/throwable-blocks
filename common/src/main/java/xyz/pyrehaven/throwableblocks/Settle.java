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
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * How a thrown falling block comes to rest. Vanilla places a falling block the instant it touches
 * the ground, and breaks it if that exact spot won't hold it. A thrown block instead bounces off
 * what it hits, slides along the ground (further on slippery blocks), and only lets vanilla place
 * it once it has stopped somewhere it can. If it stops somewhere it can't (a torch, a slab, an
 * edge), it hops toward a spot that works and tries again, for as long as it takes.
 *
 * <p>Exceptions: touching honey places it right there, and blocks set to shatter break on their
 * first landing like a falling stalactite. Damage stays vanilla's: every landing runs vanilla's own
 * falling-block damage. Everything here runs on the server only.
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

    private Settle() {}

    /**
     * Runs right after vanilla moves the block each tick. {@code before} is the motion it tried to
     * move with, so bounces can send that speed back the way it came.
     */
    public static void afterMove(FallingBlockEntity block, Vec3 before) {
        if (!(block.level() instanceof ServerLevel level) || block.isRemoved()) {
            return;
        }
        Config.BlockSettings settings = settingsOf(block);
        block.time = Math.min(block.time, HELD_TIME);
        if (settings.shatters()) {
            return;
        }
        boolean touched = block.horizontalCollision || block.verticalCollision;
        if (touched && settings.sticksToHoney()
                && touching(level, block, state -> state.getBlock() instanceof HoneyBlock)
                && stickToHoney(level, block)) {
            return;
        }

        Vec3 after = block.getDeltaMovement();
        double x = after.x;
        double y = after.y;
        double z = after.z;
        boolean bounced = false;

        if (block.verticalCollisionBelow && before.y < 0) {
            boolean slime = level.getBlockState(block.getBlockPosBelowThatAffectsMyMovement()).getBlock() instanceof SlimeBlock;
            y = bounceBack(before.y, slime ? settings.slimeBounce() : settings.bounce());
            bounced = y != 0;
        } else if (block.verticalCollision && !block.verticalCollisionBelow && before.y > 0) {
            y = bounceBack(before.y, settings.bounce());
        }
        if (block.horizontalCollision) {
            if (after.x == 0 && before.x != 0) {
                x = bounceBack(before.x, wallBounce(level, block, Direction.Axis.X, before.x, settings));
                bounced |= x != 0;
            }
            if (after.z == 0 && before.z != 0) {
                z = bounceBack(before.z, wallBounce(level, block, Direction.Axis.Z, before.z, settings));
                bounced |= z != 0;
            }
        }
        if (block.onGround() && y <= 0) {
            double grip = grip(level, block, settings);
            x *= grip;
            z *= grip;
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
        Config.BlockSettings settings = settingsOf(block);
        if (settings.shatters() || dropCancelled) {
            // A spike breaks on landing; an anvil that vanilla already wore out disappears. Both vanilla.
            return true;
        }
        Vec3 motion = block.getDeltaMovement();
        if (motion.horizontalDistance() > STOPPED_SPEED || motion.y > 0) {
            return false;
        }
        BlockPos here = block.blockPosition();
        if (canPlace(level, block.getBlockState(), here)) {
            return true;
        }
        hopTowardSpace(level, block, here);
        return false;
    }

    /** The same checks vanilla makes before placing a landed falling block. */
    static boolean canPlace(ServerLevel level, BlockState state, BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        if (current.is(Blocks.MOVING_PISTON)) {
            return false;
        }
        boolean mayReplace = current.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
        boolean wouldKeepFalling = FallingBlock.isFree(level.getBlockState(pos.below()));
        return mayReplace && !wouldKeepFalling && state.canSurvive(level, pos);
    }

    /**
     * Speed kept per tick on the ground: the floor's own slipperiness (ice, blue ice, modded
     * blocks...) with vanilla's walking grip, made grippier by weight and looser by the block's slide.
     */
    static double grip(double floorSlipperiness, Config.BlockSettings settings) {
        double loss = (1.0 - floorSlipperiness * GROUND_GRIP) * Math.sqrt(settings.weight()) / settings.slide();
        return Math.clamp(1.0 - loss, 0.0, 0.99);
    }

    /** Reverses a speed and keeps {@code share} of it; tiny bounces become a full stop. */
    static double bounceBack(double speed, double share) {
        double back = -speed * share;
        return Math.abs(back) < SMALLEST_BOUNCE ? 0.0 : back;
    }

    private static double grip(ServerLevel level, FallingBlockEntity block, Config.BlockSettings settings) {
        Block floor = level.getBlockState(block.getBlockPosBelowThatAffectsMyMovement()).getBlock();
        return grip(floor.getFriction(), settings);
    }

    private static double wallBounce(
            ServerLevel level, FallingBlockEntity block, Direction.Axis axis, double speed, Config.BlockSettings settings) {
        Direction side = Direction.fromAxisAndDirection(axis,
                speed > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        AABB face = block.getBoundingBox().expandTowards(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(TOUCH_MARGIN));
        boolean slime = anyBlock(level, face, state -> state.getBlock() instanceof SlimeBlock);
        return slime ? settings.slimeBounce() : settings.bounce();
    }

    /**
     * Places the block where it is, the way vanilla does when it lands; sand on a honey wall then
     * falls as normal. False if that spot is taken, so the block just carries on.
     */
    private static boolean stickToHoney(ServerLevel level, FallingBlockEntity block) {
        BlockPos pos = block.blockPosition();
        BlockState current = level.getBlockState(pos);
        BlockState state = block.getBlockState();
        boolean mayReplace = current.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
        if (!mayReplace || current.is(Blocks.MOVING_PISTON) || !level.setBlockAndUpdate(pos, state)) {
            return false;
        }
        block.discard();
        if (state.getBlock() instanceof Fallable fallable) {
            fallable.onLand(level, pos, state, current, block);
        }
        return true;
    }

    /** A small jump toward the nearest spot that would hold the block, or a random one if none is near. */
    private static void hopTowardSpace(ServerLevel level, FallingBlockEntity block, BlockPos here) {
        BlockPos target = nearestPlaceable(level, block.getBlockState(), here);
        Vec3 from = block.position();
        Vec3 direction;
        double up = 0.32;
        if (target != null) {
            Vec3 to = Vec3.atBottomCenterOf(target);
            direction = new Vec3(to.x - from.x, 0, to.z - from.z);
            if (target.getY() > here.getY()) {
                up = 0.45;
            }
        } else {
            RandomSource random = level.getRandom();
            double angle = random.nextDouble() * Math.PI * 2;
            direction = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        }
        double distance = direction.length();
        Vec3 sideways = distance < 1.0E-4 ? Vec3.ZERO : direction.scale(Math.clamp(distance * 0.12, 0.1, 0.3) / distance);
        block.setDeltaMovement(sideways.x, up, sideways.z);
        tellPlayers(block);
    }

    private static BlockPos nearestPlaceable(ServerLevel level, BlockState state, BlockPos here) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dy : new int[] {0, 1, -1}) {
            for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
                for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos candidate = here.offset(dx, dy, dz);
                    double distance = dx * dx + dz * dz + Math.abs(dy) * 0.5;
                    if (distance < bestDistance && canPlace(level, state, candidate)) {
                        best = candidate;
                        bestDistance = distance;
                    }
                }
            }
        }
        return best;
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

    private static Config.BlockSettings settingsOf(FallingBlockEntity block) {
        Config.BlockSettings settings = ThrowableList.settingsFor(block.getBlockState().getBlock());
        // Removed from the config while in the air: finish the flight with the default feel.
        return settings != null ? settings : Config.BlockSettings.DEFAULT;
    }
}
