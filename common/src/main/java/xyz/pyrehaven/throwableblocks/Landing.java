package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.UUID;

/**
 * Placing a thrown falling block, and whether its thrower may build there. Every placement of a
 * thrown block goes through {@link #allowed}: ours ({@link #place}) and vanilla's own landing, which
 * {@code FallingBlockEntityMixin} routes through {@link #vanillaMayPlace}. A denied block is never
 * placed: it drops as its item, the way vanilla drops a falling block that can't land.
 */
public final class Landing {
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
     * also whether its thrower may build there. False sends vanilla into its "can't land here"
     * branch: the entity is removed and drops its item (if its drops are on).
     */
    public static boolean vanillaMayPlace(FallingBlockEntity block, ThrownState thrown, BlockPos pos) {
        return block.level() instanceof ServerLevel level && allowed(level, thrown.owner(), pos);
    }

    /**
     * Stops it dead and places it at {@code pos}, the way vanilla places a landed falling block
     * (then the block's own {@link Fallable#onLand}). The cell must be free to take and the block
     * must survive there; nothing needs to be under it (honey can hold it on a wall).
     */
    static Placed place(ServerLevel level, FallingBlockEntity block, ThrownState thrown, BlockPos pos) {
        BlockState state = block.getBlockState();
        if (!canReplace(level, pos) || !state.canSurvive(level, pos)) {
            return Placed.NO_ROOM;
        }
        if (!allowed(level, thrown.owner(), pos)) {
            dropAsItem(level, block);
            return Placed.DENIED;
        }
        // Take its own light out of the cell first; if it carries on, the end-of-tick follow puts it back.
        ThrowLight.release(thrown);
        BlockState replaced = level.getBlockState(pos);
        if (!level.setBlockAndUpdate(pos, state)) {
            return Placed.NO_ROOM;
        }
        block.discard();
        if (state.getBlock() instanceof Fallable fallable) {
            fallable.onLand(level, pos, state, replaced, block);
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
    }

    /** Whether a landing block may take this cell (vanilla's replaceable check, never a moving piston). */
    static boolean canReplace(ServerLevel level, BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        return !current.is(Blocks.MOVING_PISTON) && current.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
    }
}
