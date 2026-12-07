package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Light for glowing blocks in flight, server-side, with a vanilla {@code minecraft:light} block in
 * the cell the thrown block is in. Each tick the light moves with the block: the old one is removed
 * before the new one is placed, so a thrown block never has more than one light and never leaves a
 * trail. Lights only go into air or a water source, and removing one only touches a cell that is
 * still a light block. Lights are also removed when the block lands, when the entity is removed for
 * any reason, when its chunk unloads and when the server stops. At most {@link #MAX_LIGHTS_GLOBAL}
 * lights exist at once, {@link #MAX_LIGHTS_PER_PLAYER} per thrower; past that blocks fly unlit.
 */
public final class ThrowLight {
    private static final Logger LOGGER = LoggerFactory.getLogger("throwable-blocks");
    /** Tell watching players, no neighbour or shape updates, no drops. The light engine still relights. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    static final int MAX_LIGHTS_GLOBAL = 32;
    static final int MAX_LIGHTS_PER_PLAYER = 4;
    private static boolean warnedUnloaded;
    /** Thrown blocks that currently have a light, for the caps and the unload/stop sweeps. Server thread only. */
    private static final Set<ThrownState> LIT = new LinkedHashSet<>();
    private static final Caps CAPS = new Caps(MAX_LIGHTS_GLOBAL, MAX_LIGHTS_PER_PLAYER);

    private ThrowLight() {}

    /**
     * Where a thrown block's light currently is and what was there before it (air or a water source).
     * {@code chunk} is the chunk it was placed in: when a player leaves, the chunk drops out of the
     * level's loaded-chunk lookup a few ticks before it is saved, and the light is removed through it.
     */
    public record LightHandle(@Nullable ServerLevel level, BlockPos pos, boolean wasWater, @Nullable LevelChunk chunk) {}

    /** The few world operations the light needs, so the rules can be tested without a level. */
    interface Cells {
        BlockState get(BlockPos pos);

        void set(BlockPos pos, BlockState state);

        /** Inside the build height and in a chunk that is already loaded (never loads one). */
        boolean usable(BlockPos pos);
    }

    /** Called at the end of every tick of a thrown falling block. Does nothing with the config's movingLight off. */
    public static void follow(Entity entity, ThrownState state) {
        Config config = Config.current();
        if (config == null || !config.movingLight() || state.lightLevel() <= 0
                || !(entity.level() instanceof ServerLevel level)) {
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
        LightHandle before = state.light();
        LightHandle after = move(cells(level), level, before, target, state.lightLevel(), CAPS, state.owner());
        if (after != null && after != before) {
            after = new LightHandle(level, after.pos(), after.wasWater(),
                    level.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4));
        }
        state.setLight(after);
        if (after != null) {
            LIT.add(state);
        } else {
            LIT.remove(state);
        }
    }

    /**
     * One step of the follow rule. Staying in the same cell (and the light is still there) changes
     * nothing. Otherwise the old light is removed first, then a new one is placed if the target cell
     * allows it and the caps have room. Returns the handle after the step: 0 or 1 light, never more.
     */
    @Nullable
    static LightHandle move(Cells cells, @Nullable ServerLevel level, @Nullable LightHandle current, BlockPos target,
            int lightLevel, Caps caps, UUID owner) {
        if (current != null && current.pos().equals(target) && cells.get(target).is(Blocks.LIGHT)) {
            return current;
        }
        if (current != null) {
            restore(cells, current);
            caps.giveBack(owner);
        }
        if (!cells.usable(target)) {
            return null;
        }
        BlockState there = cells.get(target);
        BlockState light = lightFor(there, lightLevel);
        if (light == null || !caps.tryTake(owner)) {
            return null;
        }
        cells.set(target, light);
        return new LightHandle(level, target.immutable(), waterSource(there), null);
    }

    /** Removes this block's light, if it has one. Safe to call any number of times. */
    public static void release(ThrownState state) {
        LightHandle handle = state.light();
        if (handle != null) {
            release(state, cellsFor(handle), CAPS);
        }
    }

    /** The level while the light's chunk is loaded; after that, the chunk it was placed in. */
    @Nullable
    private static Cells cellsFor(LightHandle handle) {
        ServerLevel level = handle.level();
        if (level == null) {
            return null;
        }
        BlockPos pos = handle.pos();
        boolean loaded = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
        return loaded || handle.chunk() == null ? cells(level) : chunkCells(level, handle.chunk());
    }

    static void release(ThrownState state, @Nullable Cells cells, Caps caps) {
        LightHandle handle = state.light();
        if (handle == null) {
            return;
        }
        state.setLight(null);
        LIT.remove(state);
        caps.giveBack(state.owner());
        if (cells != null) {
            restore(cells, handle);
        }
    }

    /**
     * A chunk is about to be saved or is unloading: remove every light of ours in it, so a chunk is
     * never written to disk with one (a block still flying puts its light back on its next tick).
     * Through the level while the chunk is still in its loaded-chunk lookup (so watching players
     * see it go), else straight into the chunk. On unload the light is normally already gone,
     * removed when the block stopped ticking.
     */
    public static void releaseChunk(ServerLevel level, ChunkAccess chunk) {
        if (LIT.isEmpty()) {
            return;
        }
        ChunkPos chunkPos = chunk.getPos();
        Cells cells = level.getChunkSource().getChunkNow(chunkPos.x(), chunkPos.z()) == chunk
                ? cells(level) : chunkCells(level, chunk);
        for (ThrownState state : new ArrayList<>(LIT)) {
            LightHandle handle = state.light();
            if (handle != null && handle.level() == level
                    && new ChunkPos(handle.pos().getX() >> 4, handle.pos().getZ() >> 4).equals(chunkPos)) {
                release(state, cells, CAPS);
            }
        }
    }

    /** The server is stopping (before the worlds save): remove every light and forget everything. */
    public static void releaseAll() {
        for (ThrownState state : new ArrayList<>(LIT)) {
            release(state);
        }
        LIT.clear();
        CAPS.clear();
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

    /** Counts lights in use, in total and per thrower. */
    static final class Caps {
        private final int maxTotal;
        private final int maxPerOwner;
        private final Map<UUID, Integer> perOwner = new HashMap<>();
        private int total;

        Caps(int maxTotal, int maxPerOwner) {
            this.maxTotal = maxTotal;
            this.maxPerOwner = maxPerOwner;
        }

        boolean tryTake(UUID owner) {
            if (total >= maxTotal || perOwner.getOrDefault(owner, 0) >= maxPerOwner) {
                return false;
            }
            total++;
            perOwner.merge(owner, 1, Integer::sum);
            return true;
        }

        void giveBack(UUID owner) {
            Integer count = perOwner.get(owner);
            if (count == null) {
                return;
            }
            total--;
            if (count <= 1) {
                perOwner.remove(owner);
            } else {
                perOwner.put(owner, count - 1);
            }
        }

        int total() {
            return total;
        }

        int of(UUID owner) {
            return perOwner.getOrDefault(owner, 0);
        }

        void clear() {
            perOwner.clear();
            total = 0;
        }
    }

    private static Cells chunkCells(ServerLevel level, ChunkAccess chunk) {
        return new Cells() {
            @Override
            public BlockState get(BlockPos pos) {
                return chunk.getBlockState(pos);
            }

            @Override
            public void set(BlockPos pos, BlockState state) {
                chunk.setBlockState(pos, state, FLAGS);
                level.getChunkSource().getLightEngine().checkBlock(pos);
            }

            @Override
            public boolean usable(BlockPos pos) {
                return level.isInWorldBounds(pos);
            }
        };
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
