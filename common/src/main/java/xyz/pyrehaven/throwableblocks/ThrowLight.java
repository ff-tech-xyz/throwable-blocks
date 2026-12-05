package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Light for glowing blocks in flight, server-side, with a vanilla {@code minecraft:light} block in
 * the cell the thrown block is in. Each tick the light moves with the block: the old one is removed
 * before the new one is placed, so a thrown block never has more than one light and never leaves a
 * trail. Lights only go into air or a water source, and removing one only touches a cell that is
 * still a light block.
 */
public final class ThrowLight {
    private static final Logger LOGGER = LoggerFactory.getLogger("throwable-blocks");
    /** Tell watching players, no neighbour or shape updates, no drops. The light engine still relights. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static boolean warnedUnloaded;

    private ThrowLight() {}

    /** Where a thrown block's light currently is, and what was there before it (air or a water source). */
    public record LightHandle(@Nullable ServerLevel level, BlockPos pos, boolean wasWater) {}

    /** The few world operations the light needs, so the rules can be tested without a level. */
    interface Cells {
        BlockState get(BlockPos pos);

        void set(BlockPos pos, BlockState state);

        /** Inside the build height and in a chunk that is already loaded (never loads one). */
        boolean usable(BlockPos pos);
    }

    /** Called at the end of every tick of a thrown falling block. */
    public static void follow(Entity entity, ThrownState state) {
        if (state.lightLevel() <= 0 || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (entity.isRemoved()) {
            release(state);
            return;
        }
        BlockPos target = BlockPos.containing(entity.getX(), entity.getY() + entity.getBbHeight() / 2.0, entity.getZ());
        LightHandle handle = state.light();
        if (handle != null && handle.level() != level) {
            release(state);
        }
        state.setLight(move(cells(level), level, state.light(), target, state.lightLevel()));
    }

    /**
     * One step of the follow rule. Staying in the same cell (and the light is still there) changes
     * nothing. Otherwise the old light is removed first, then a new one is placed if the target cell
     * allows it. Returns the handle after the step: 0 or 1 light, never more.
     */
    @Nullable
    static LightHandle move(Cells cells, @Nullable ServerLevel level, @Nullable LightHandle current, BlockPos target, int lightLevel) {
        if (current != null && current.pos().equals(target) && cells.get(target).is(Blocks.LIGHT)) {
            return current;
        }
        if (current != null) {
            restore(cells, current);
        }
        if (!cells.usable(target)) {
            return null;
        }
        BlockState there = cells.get(target);
        BlockState light = lightFor(there, lightLevel);
        if (light == null) {
            return null;
        }
        cells.set(target, light);
        return new LightHandle(level, target.immutable(), waterSource(there));
    }

    /** Removes this block's light, if it has one. Safe to call any number of times. */
    public static void release(ThrownState state) {
        LightHandle handle = state.light();
        if (handle == null) {
            return;
        }
        state.setLight(null);
        if (handle.level() != null) {
            restore(cells(handle.level()), handle);
        }
    }

    /** Puts back air or water, but only if the cell is still a light block (someone may have replaced it). */
    static void restore(Cells cells, LightHandle handle) {
        if (!cells.usable(handle.pos())) {
            if (!warnedUnloaded) {
                warnedUnloaded = true;
                LOGGER.warn("A thrown block's light at {} was in an unloaded chunk and was left alone.", handle.pos());
            }
            return;
        }
        if (cells.get(handle.pos()).is(Blocks.LIGHT)) {
            cells.set(handle.pos(), handle.wasWater() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }

    /** Only air (any kind) or a water source may hold a light. Never lava, flowing water or anything else. */
    static boolean placeable(BlockState state) {
        return state.isAir() || waterSource(state);
    }

    /** The light block to put in a cell holding {@code there}, or null if that cell may not hold one. */
    @Nullable
    static BlockState lightFor(BlockState there, int lightLevel) {
        if (!placeable(there)) {
            return null;
        }
        return Blocks.LIGHT.defaultBlockState()
                .setValue(LightBlock.LEVEL, Math.clamp(lightLevel, 0, 15))
                .setValue(LightBlock.WATERLOGGED, waterSource(there));
    }

    private static boolean waterSource(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    private static Cells cells(ServerLevel level) {
        return new Cells() {
            @Override
            public BlockState get(BlockPos pos) {
                return level.getBlockState(pos);
            }

            @Override
            public void set(BlockPos pos, BlockState state) {
                level.setBlock(pos, state, FLAGS);
            }

            @Override
            public boolean usable(BlockPos pos) {
                return level.isInWorldBounds(pos)
                        && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
            }
        };
    }
}
