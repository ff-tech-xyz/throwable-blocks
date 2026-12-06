package xyz.pyrehaven.throwableblocks;

import com.mojang.math.Transformation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import xyz.pyrehaven.throwableblocks.mixin.BlockDisplayInvoker;
import xyz.pyrehaven.throwableblocks.mixin.DisplayInvoker;
import xyz.pyrehaven.throwableblocks.mixin.FallingBlockEntityInvoker;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Draws a thrown block whose model is offset per block column (flowers, modded blocks with an
 * offset) with a vanilla {@code block_display} instead of the falling block. A vanilla client draws
 * a falling block with the random model offset of the block column it is in, so such a block jumps
 * sideways every column it crosses; a block display has no such offset and glides between
 * positions. It shows the thrown block exactly as it flies (turned to its flight, see
 * {@link Orient}), only never waterlogged. The real falling block still does all the flying, damage
 * and landing; its spawn packet just tells clients it is air, so they draw nothing for it (see
 * {@code FallingBlockEntityMixin}). The display follows it every tick and is removed whenever it
 * goes: landing, kill, timeout, stops ticking, chunk unload, server stop. It is never saved, so a
 * restart can't leave one behind. Blocks without such an offset (sand, logs, anvils...) and TNT are
 * untouched: the falling block itself is drawn.
 */
public final class ThrowDisplay {
    /** Scoreboard tag on every display, so they are easy to find (and clean up by hand) in game. */
    public static final String TAG = "throwableblocks_display";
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

    /** Fastest a block may be turned: less than this many degrees from the last sent rotation is not worth a packet. */
    static final double MIN_TURN_DEGREES = 1.0;
    /** Slower than this (blocks per tick) a block has no heading: it keeps its last rotation. */
    static final double MIN_SPEED = 0.01;
    /** Ticks the client takes to turn to each new rotation (the display's interpolation_duration). */
    static final int TURN_TICKS = 2;

    /** A thrown block gets a display if its model is offset per block column, or it points somewhere and so turns in flight. */
    static boolean wanted(BlockState flying) {
        return flying.hasOffsetFunction() || Orient.pointable(flying);
    }

    /** The rotation that turns the base pointing direction onto the velocity; {@code last} when it is nearly still. */
    static Quaternionf rotationFor(Vector3fc pointing, Vec3 velocity, Quaternionf last) {
        double length = velocity.length();
        if (length < MIN_SPEED) {
            return last;
        }
        Vector3f to = new Vector3f((float) (velocity.x / length), (float) (velocity.y / length), (float) (velocity.z / length));
        if (pointing.dot(to) < -0.99999F) {
            // Pointing exactly away: any half turn will do, about a stable axis.
            Vector3f axis = pointing.cross(new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f());
            if (axis.lengthSquared() < 1.0E-6F) {
                axis = pointing.cross(new Vector3f(0.0F, 0.0F, 1.0F), new Vector3f());
            }
            return new Quaternionf().fromAxisAngleRad(axis.normalize(), (float) Math.PI);
        }
        return new Quaternionf().rotationTo(pointing, to);
    }

    /** Where to put the display so that turning it by {@code rotation} keeps the block's centre on the entity's (it doesn't orbit). */
    static Vector3f translationFor(Quaternionf rotation) {
        Vector3f centre = new Vector3f(0.5F, 0.5F, 0.5F).rotate(rotation);
        return new Vector3f(0.0F, 0.5F, 0.0F).sub(centre);
    }

    /**
     * The real block lands as whatever state it has, so it is kept turned to the nearest facing or axis of
     * the way it is moving, every tick. Nobody sees it (clients draw the display), and it stays as it was
     * while the block is nearly still, so it lands the way it was last going.
     */
    static void landFacing(Entity entity, Vec3 velocity) {
        if (entity instanceof FallingBlockEntity falling && velocity.length() >= MIN_SPEED) {
            BlockState now = falling.getBlockState();
            BlockState turned = Orient.toFlight(now, velocity);
            if (turned != now) {
                ((FallingBlockEntityInvoker) falling).throwableBlocks$setBlockState(turned);
            }
        }
    }

    /** Whether the new rotation differs enough from the last sent one to send it. */
    static boolean turned(Quaternionf sent, Quaternionf now) {
        double dot = Math.min(1.0, Math.abs(sent.dot(now)));
        return Math.toDegrees(2.0 * Math.acos(dot)) > MIN_TURN_DEGREES;
    }

    private static Transformation pose(Quaternionf rotation) {
        return new Transformation(translationFor(rotation), rotation, new Vector3f(1.0F, 1.0F, 1.0F), new Quaternionf());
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
        // A pointable block is drawn in its base pose and rotated onto its velocity; any other keeps its own state.
        BlockState base = Orient.base(flying);
        Direction pointing = Orient.pointing(base);
        Vector3fc axis = pointing == null ? null
                : new Vector3f(pointing.getStepX(), pointing.getStepY(), pointing.getStepZ());
        Quaternionf rotation = axis == null ? new Quaternionf() : rotationFor(axis, falling.getDeltaMovement(), new Quaternionf());
        ((BlockDisplayInvoker) display).throwableBlocks$setBlockState(shownState(base));
        ((DisplayInvoker) display).throwableBlocks$setTransformation(pose(rotation));
        ((DisplayInvoker) display).throwableBlocks$setPosRotInterpolationDuration(TELEPORT_TICKS);
        ((DisplayInvoker) display).throwableBlocks$setTransformationInterpolationDuration(TURN_TICKS);
        ((DisplayInvoker) display).throwableBlocks$setTransformationInterpolationDelay(0);
        state.setPointing(axis, rotation);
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
        turn(entity, shown.display(), state);
    }

    /** Turns a pointable block's display toward where the block is going (once it has turned a degree), at most once a tick. */
    private static void turn(Entity entity, Display.BlockDisplay display, ThrownState state) {
        Vector3fc pointing = state.pointing();
        if (pointing == null) {
            return;
        }
        Vec3 velocity = entity.getDeltaMovement();
        landFacing(entity, velocity);
        Quaternionf rotation = rotationFor(pointing, velocity, state.sentRotation());
        if (turned(state.sentRotation(), rotation)) {
            ((DisplayInvoker) display).throwableBlocks$setTransformation(pose(rotation));
            state.setPointing(pointing, rotation);
        }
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
