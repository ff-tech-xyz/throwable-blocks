package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Placing a thrown falling block, and whether its thrower may build there. Every placement of a
 * thrown block goes through {@link #allowed}: ours ({@link #place}) and vanilla's own landing, which
 * {@code FallingBlockEntityMixin} routes through {@link #vanillaMayPlace}. A denied block is never
 * placed: it drops as its item, the way vanilla drops a falling block that can't land.
 */
public final class Landing {
    /** After this many ticks (15 s) a thrown block gives up and vanilla drops it as an item. */
    static final int FLIGHT_LIMIT = 300;
    /** Vanilla drops a falling block once its in-air time passes 600. */
    private static final int VANILLA_DROP_TIME = 601;

    private Landing() {}

    /** What {@link #place} did. */
    enum Placed {
        /** It is in the world now; the entity is gone. */
        PLACED,
        /** Its thrower may not build there: it dropped as an item; the entity is gone. */
        DENIED,
        /** The cell can't take it; nothing changed. */
        NO_ROOM
    }

    /**
     * Wraps vanilla's "has it landed?" check. Answering true hands the block to vanilla, which places
     * it (or, for a block that can't stay there, drops it as an item). Answering false keeps it
     * moving, or means it was dealt with here. It may stop as soon as it is not going up (on ice only
     * once it has stopped, see {@link Surface}). It is placed where it is if that spot holds it,
     * else it heads for a spot that does ({@link SettleSlide}), else it is left to vanilla. A
     * two-block block is always placed (or dropped) here, never by vanilla.
     */
    public static boolean readyToLand(FallingBlockEntity block, boolean vanillaOnGround, boolean dropCancelled) {
        if (!vanillaOnGround || !(block.level() instanceof ServerLevel level)) {
            return vanillaOnGround;
        }
        ThrownState state = stateOf(block);
        if (dropCancelled) {
            ThrowLight.release(state);
            // An anvil that vanilla already wore out disappears, the vanilla way.
            return true;
        }
        Vec3 motion = block.getDeltaMovement();
        // A settle slide is a deliberate roll: on ice too it places the moment its cell holds it.
        boolean slippery = !state.settling() && Surface.slippery(Surface.floorFriction(level, block));
        if (motion.y > 0 || slippery && motion.horizontalDistance() > Surface.STOPPED_SPEED) {
            // Still going up (a slime bounce), or still sliding on ice.
            return false;
        }
        // Take its own light out of the way before asking whether it can be placed here.
        // If it moves on instead, the end-of-tick follow puts the light back.
        ThrowLight.release(state);
        BlockPos here = block.blockPosition();
        BlockState flying = block.getBlockState();
        boolean twoBlock = twoBlock(flying);
        if (canPlace(level, flying, here)) {
            state.clearSettle();
            if (twoBlock) {
                // Placed whole here, never by vanilla (which would place only its base half).
                if (place(level, block, state, here) == Placed.NO_ROOM) {
                    dropAsItem(level, block);
                }
                return false;
            }
            return true;
        }
        if (SettleSlide.toward(level, block, state, here, Throwables.kindOf(flying).weight())) {
            return false;
        }
        state.clearSettle();
        if (twoBlock) {
            // No spot for both halves nearby.
            dropAsItem(level, block);
            return false;
        }
        // No spot nearby: vanilla places it here or drops it as an item.
        return true;
    }

    /**
     * Once it has flown {@link #FLIGHT_LIMIT} ticks, its in-air time is pushed past vanilla's limit so
     * vanilla drops it as an item. Before that its time runs as vanilla's own, so vanilla's other
     * check (out of the world, below the bottom or above the top, after 5 s) still drops it.
     */
    static void timeOut(FallingBlockEntity block) {
        if (block.tickCount >= FLIGHT_LIMIT) {
            block.time = VANILLA_DROP_TIME;
        }
    }

    static ThrownState stateOf(FallingBlockEntity block) {
        return ((ThrownEntity) block).throwableBlocks$thrown();
    }

    /**
     * Whether the thrower may build in every one of these cells: they are online, may build at all
     * (not adventure or spectator mode), and the level lets them interact there, which is vanilla's
     * spawn protection and world border check (claim mods hook the same check). An offline or
     * unknown thrower is never allowed.
     */
    static boolean allowed(ServerLevel level, UUID owner, BlockPos... cells) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || !player.mayBuild()) {
            return false;
        }
        for (BlockPos cell : cells) {
            if (!level.mayInteract(player, cell)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Vanilla's landing asks whether the block survives at {@code pos}; for a thrown block that is
     * also whether its thrower may build there, and never for a two-block block (vanilla would
     * place only its base half; those are placed by {@link #place}). False sends vanilla into its
     * "can't land here" branch: the entity is removed and drops its item (if its drops are on).
     */
    public static boolean vanillaMayPlace(FallingBlockEntity block, ThrownState thrown, BlockPos pos) {
        return block.level() instanceof ServerLevel level && secondCell(block.getBlockState(), pos) == null
                && allowed(level, thrown.owner(), pos);
    }

    /**
     * Whether a landing block can be placed at {@code pos}, the same checks vanilla makes for a
     * landed falling block (a free cell, something under it, the block survives there), plus for a
     * two-block block a free cell for its other half inside the world, which is what vanilla's own
     * placement of a door, bed or tall plant checks.
     */
    static boolean canPlace(ServerLevel level, BlockState state, BlockPos pos) {
        return !FallingBlock.isFree(level.getBlockState(pos.below())) && fits(level, state, pos);
    }

    /** Free cells for the block (and its other half) and it survives there; nothing needs to be under it. */
    private static boolean fits(ServerLevel level, BlockState state, BlockPos pos) {
        if (!canReplace(level, pos) || !state.canSurvive(level, pos)) {
            return false;
        }
        BlockPos second = secondCell(state, pos);
        return second == null || level.isInWorldBounds(second) && canReplace(level, second);
    }

    /**
     * Stops it dead and places it at {@code pos}, the way vanilla places a landed falling block
     * (waterlogged in a water source, then the block's own {@link Fallable#onLand}); a two-block
     * block also gets its other half, from the block's own {@code setPlacedBy} like a player's
     * placement. The cells must be free to take and the block must survive there; nothing needs to
     * be under it (honey can hold it on a wall). The thrower must be allowed to build in every cell.
     */
    static Placed place(ServerLevel level, FallingBlockEntity block, ThrownState thrown, BlockPos pos) {
        BlockState state = block.getBlockState();
        if (!fits(level, state, pos)) {
            return Placed.NO_ROOM;
        }
        BlockPos second = secondCell(state, pos);
        if (!(second == null ? allowed(level, thrown.owner(), pos) : allowed(level, thrown.owner(), pos, second))) {
            dropAsItem(level, block);
            return Placed.DENIED;
        }
        // Take its own light out of the cell first (it may hold the water that waterlogs the block);
        // if it carries on, the end-of-tick follow puts it back.
        ThrowLight.release(thrown);
        BlockState replaced = level.getBlockState(pos);
        BlockState placed = state.hasProperty(BlockStateProperties.WATERLOGGED)
                && level.getFluidState(pos).getType() == Fluids.WATER
                ? state.setValue(BlockStateProperties.WATERLOGGED, true) : state;
        if (!level.setBlockAndUpdate(pos, placed)) {
            return Placed.NO_ROOM;
        }
        block.discard();
        // Nothing more drops from it: vanilla's own end-of-flight drop still runs this tick.
        block.dropItem = false;
        if (second != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(thrown.owner());
            placed.getBlock().setPlacedBy(level, pos, placed, player, new ItemStack(placed.getBlock()));
            if (!level.getBlockState(second).is(placed.getBlock())) {
                // A block whose setPlacedBy doesn't add its other half (no vanilla one): add it here.
                level.setBlockAndUpdate(second, otherHalf(placed));
            }
        }
        if (placed.getBlock() instanceof Fallable fallable) {
            fallable.onLand(level, pos, placed, replaced, block);
        }
        return Placed.PLACED;
    }

    /**
     * Removes it and drops its block as an item, exactly when vanilla would drop a falling block
     * that can't land: only if it drops items at all and the doEntityDrops rule is on.
     */
    static void dropAsItem(ServerLevel level, FallingBlockEntity block) {
        block.discard();
        if (block.dropItem && level.getGameRules().get(GameRules.ENTITY_DROPS)) {
            block.spawnAtLocation(level, block.getBlockState().getBlock());
        }
        block.dropItem = false;
    }

    /**
     * Two-block blocks that land whole: anything with a lower/upper half (doors, tall flowers, tall
     * grass, large ferns, small dripleaf, modded ones) or a foot/head part and a horizontal facing
     * (beds). Not tall seagrass (needs water) or the pitcher crop (a crop, one block while young):
     * those fly and land as one block and get a warning ({@link Throwables#caveat}).
     */
    static boolean twoBlock(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof TallSeagrassBlock || block instanceof PitcherCropBlock) {
            return false;
        }
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || state.hasProperty(BlockStateProperties.BED_PART) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING);
    }

    /** The half a two-block block flies and lands as: the lower half, the bed's foot. Any other state as it is. */
    static BlockState baseHalf(BlockState state) {
        if (!twoBlock(state)) {
            return state;
        }
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                ? state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
                : state.setValue(BlockStateProperties.BED_PART, BedPart.FOOT);
    }

    /** The other half of a two-block block's base half: the upper half, the bed's head. */
    static BlockState otherHalf(BlockState base) {
        return base.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                ? base.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
                : base.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
    }

    /**
     * Where the other half of a two-block block goes when its base half lands at {@code pos}: the
     * cell above for a lower half, the cell its facing points to for a bed's foot (so the head is
     * the way it flew). Null for any other state, which is one block.
     */
    @Nullable
    static BlockPos secondCell(BlockState state, BlockPos pos) {
        if (!twoBlock(state)) {
            return null;
        }
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : null;
        }
        return state.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT
                ? pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING)) : null;
    }

    /** Whether a landing block may take this cell (vanilla's replaceable check, never a moving piston). */
    static boolean canReplace(ServerLevel level, BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        return !current.is(Blocks.MOVING_PISTON) && current.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
    }
}
