package xyz.pyrehaven.throwableblocks;

import com.mojang.math.Transformation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import xyz.pyrehaven.throwableblocks.mixin.BlockDisplayInvoker;
import xyz.pyrehaven.throwableblocks.mixin.DisplayInvoker;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Draws a thrown block whose model is offset per block column (pointed dripstone, flowers, modded
 * blocks with an offset) with a vanilla {@code block_display} instead of the falling block. A
 * vanilla client draws a falling block with the random model offset of the block column it is
 * in, so such a block jumps sideways every column it crosses; a block display has no such offset
 * and glides between positions. It shows the thrown block exactly as it flies (turned to its
 * flight, see {@link Orient}), only never waterlogged. The real falling block still does all the flying, damage,
 * landing and shattering; its spawn packet just tells clients it is air, so they draw nothing for
 * it (see {@code FallingBlockEntityMixin}). The display follows it every tick and is removed
 * whenever it goes: landing, shatter, kill, timeout, stops ticking, chunk unload, server stop. It
 * is never saved, so a restart can't leave one behind. Blocks without such an offset (sand, logs,
 * anvils...) and TNT are untouched: the falling block itself is drawn.
 */
public final class ThrowDisplay {
    /** Scoreboard tag on every display, so they are easy to find (and clean up by hand) in game. */
    public static final String TAG = "throwableblocks_display";
    /** Block displays draw from their corner; this centres the block on the falling block's bottom centre. */
    static final Vector3fc TRANSLATION = new Vector3f(-0.5F, 0.0F, -0.5F);
    /** Ticks the client takes to glide to each new position (the display's teleport_duration). */
    static final int TELEPORT_TICKS = 2;
    /** Displays that currently follow a thrown block, for the unload/stop sweeps. Server thread only. */
    private static final Set<ThrownState> SHOWN = new LinkedHashSet<>();

    private ThrowDisplay() {}

    /** The few things the cleanup needs from a display, so the rules can be tested without a level. */
    interface Shown {
        /** The level it is in (compared by identity only). */
        @Nullable
        Object level();

        int chunkX();

        int chunkZ();

        void remove();
    }

    /** Only a thrown block whose model the client offsets per block column gets a display. */
    static boolean wanted(BlockState flying) {
        return flying.hasOffsetFunction();
    }

    /** What the display shows: the thrown block as it flies, never waterlogged. */
    static BlockState shownState(BlockState flying) {
        return flying.hasProperty(BlockStateProperties.WATERLOGGED)
                ? flying.setValue(BlockStateProperties.WATERLOGGED, false) : flying;
    }

    /** Whether a display draws this thrown block. */
    public static boolean shown(ThrownState state) {
        return state.display() != null;
    }

    /** The block id sent in a falling block's spawn packet: air when a display draws it instead. */
    public static int packetStateId(boolean hasDisplay, int realId, int airId) {
        return hasDisplay ? airId : realId;
    }

    /** A display whose falling block is gone, or no longer points back at it, removes itself. */
    static boolean orphaned(boolean ownerGone, boolean ownerShowsThis) {
        return ownerGone || !ownerShowsThis;
    }

    /**
     * Gives a thrown block with a per-column offset its display. Call before the falling block is
     * added to the level, so its spawn packet is already the hidden one. Does nothing for any other block.
     */
    public static void attach(ServerLevel level, Entity falling, BlockState flying, ThrownState state) {
        if (state.display() != null || !wanted(flying)) {
            return;
        }
        // Looked up by id: the EntityType constants moved to another class between supported versions.
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("block_display"));
        if (!(type.create(level, EntitySpawnReason.TRIGGERED) instanceof Display.BlockDisplay display)) {
            return;
        }
        ((BlockDisplayInvoker) display).throwableBlocks$setBlockState(shownState(flying));
        ((DisplayInvoker) display).throwableBlocks$setTransformation(
                new Transformation(TRANSLATION, new Quaternionf(), new Vector3f(1.0F, 1.0F, 1.0F), new Quaternionf()));
        ((DisplayInvoker) display).throwableBlocks$setPosRotInterpolationDuration(TELEPORT_TICKS);
        // View range 1.0, no shadow and no glow are already the display defaults.
        display.addTag(TAG);
        display.setPos(falling.getX(), falling.getY(), falling.getZ());
        ((DisplayEntity) display).throwableBlocks$setDisplayOwner(falling);
        if (!level.addFreshEntity(display)) {
            return;
        }
        state.setDisplay(new EntityShown(display));
        SHOWN.add(state);
    }

    /**
     * Called at the end of every tick of a thrown falling block: moves the display to it, removes
     * the display once the block is gone, and gives it a new one if its display went missing.
     */
    public static void follow(Entity entity, ThrownState state) {
        EntityShown shown = state.display() instanceof EntityShown e ? e : null;
        if (entity.isRemoved()) {
            release(state);
            return;
        }
        if (shown != null && (shown.display().isRemoved() || shown.display().level() != entity.level())) {
            release(state);
            shown = null;
        }
        if (shown == null) {
            if (entity.level() instanceof ServerLevel level && entity instanceof FallingBlockEntity falling) {
                attach(level, falling, falling.getBlockState(), state);
            }
            return;
        }
        shown.display().setPos(entity.getX(), entity.getY(), entity.getZ());
    }

    /** Called at the start of a display's tick: one left behind by its falling block removes itself. */
    public static void checkOwner(Entity display, Entity owner) {
        ThrownState state = ((ThrownEntity) owner).throwableBlocks$thrown();
        boolean showsThis = state != null && state.display() instanceof EntityShown e && e.display() == display;
        if (orphaned(owner.isRemoved(), showsThis)) {
            display.discard();
        }
    }

    /** Removes this block's display, if it has one. Safe to call any number of times. */
    public static void release(ThrownState state) {
        Shown shown = state.display();
        state.setDisplay(null);
        SHOWN.remove(state);
        if (shown != null) {
            shown.remove();
        }
    }

    /** A chunk is unloading: remove every display still in it. */
    public static void releaseChunk(ServerLevel level, ChunkAccess chunk) {
        releaseChunk(level, chunk.getPos());
    }

    static void releaseChunk(Object level, ChunkPos chunk) {
        for (ThrownState state : new ArrayList<>(SHOWN)) {
            Shown shown = state.display();
            if (shown == null) {
                SHOWN.remove(state);
            } else if (shown.level() == level && new ChunkPos(shown.chunkX(), shown.chunkZ()).equals(chunk)) {
                release(state);
            }
        }
    }

    /** The server is stopping (before the worlds save): remove every display. */
    public static void releaseAll() {
        for (ThrownState state : new ArrayList<>(SHOWN)) {
            release(state);
        }
        SHOWN.clear();
    }

    /** Tracks a display for the sweeps (tests use this with fake displays). */
    static void track(ThrownState state, Shown shown) {
        state.setDisplay(shown);
        SHOWN.add(state);
    }

    /** How many displays are being tracked. */
    static int live() {
        return SHOWN.size();
    }

    /** The real display entity. */
    private record EntityShown(Display.BlockDisplay display) implements Shown {
        @Override
        public Object level() {
            return display.level();
        }

        @Override
        public int chunkX() {
            return display.getBlockX() >> 4;
        }

        @Override
        public int chunkZ() {
            return display.getBlockZ() >> 4;
        }

        @Override
        public void remove() {
            display.discard();
        }
    }
}
