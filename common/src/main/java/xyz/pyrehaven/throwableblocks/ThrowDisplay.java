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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Draws some thrown blocks with a vanilla {@code block_display} instead of the falling block
 * ({@link #wanted}): a block whose model is offset per block column (flowers, spikes, modded
 * offset blocks), which a vanilla client would draw jumping sideways every column it crosses, and
 * a pointable block (a direction or axis property: end rods, logs, pistons, doors, beds...),
 * which is shown in its base pose ({@link Orient#base}) and turned onto its velocity every tick
 * ({@link #rotationFor}, sent once it has turned over {@link #MIN_TURN_DEGREES}). The display is
 * never waterlogged and glides between positions. The real falling block still does all the
 * flying, damage and landing; its spawn packet tells clients it is air, so they draw nothing for
 * it (see {@code FallingBlockEntityMixin}). The display follows it every tick and is removed
 * whenever it goes: landing, kill, timeout, stops ticking, chunk unload, server stop. It is never
 * saved, so a restart can't leave one behind. Any other block (sand, glowstone, slime) and TNT are
 * drawn as the falling block itself.
 *
 * <p>A display is never discarded where it is let go of: that happens inside vanilla's removal and
 * ticking-end callbacks and inside the display's own tick, and with mods that tick entities on
 * several threads and lock each entity while it is removed (e.g. "Async") discarding another
 * entity there deadlocks two threads. {@link #release} only detaches it from its block and queues
 * it; {@link #drain} discards the queue on the server thread at the end of every server tick and
 * when the server stops, so a display goes at most one tick late. Bookkeeping is safe from any thread.
 */
public final class ThrowDisplay {
    /** Scoreboard tag on every display, so they are easy to find (and clean up by hand) in game. */
    public static final String TAG = "throwableblocks_display";
    /** Ticks the client takes to glide to each new position (the display's teleport_duration). */
    static final int TELEPORT_TICKS = 2;
    /** Displays that currently follow a thrown block, for the unload/stop sweeps. Any thread; copy under its lock to iterate. */
    static final Set<ThrownState> SHOWN = Collections.synchronizedSet(new LinkedHashSet<>());
    /** Displays let go of and waiting to be discarded by {@link #drain}. Any thread. */
    static final Set<Shown> PENDING = ConcurrentHashMap.newKeySet();
    /** Set while {@link #drain} runs, so a discard that calls back in can't drain again. */
    private static final AtomicBoolean DRAINING = new AtomicBoolean();

    private ThrowDisplay() {}

    /** The few things the cleanup needs from a display, so the rules can be tested without a level. */
    interface Shown {
        /** The level it is in (compared by identity only). */
        @Nullable
        Object level();

        int chunkX();

        int chunkZ();

        /** Already removed, or its level is gone: nothing left to discard. */
        boolean gone();

        /** Discards it. Only {@link #drain} calls this, on the server thread. */
        void remove();

        /** Whether this is the same display as {@code other}. */
        default boolean sameAs(@Nullable Shown other) {
            return this == other;
        }
    }

    /** Fastest a block may be turned: less than this many degrees from the last sent rotation is not worth a packet. */
    static final double MIN_TURN_DEGREES = 1.0;
    /** Ticks the client takes to turn to each new rotation (the display's interpolation_duration). */
    static final int TURN_TICKS = 2;

    /** A thrown block gets a display if its model is offset per block column, or it points somewhere and so turns in flight. */
    static boolean wanted(BlockState flying) {
        return flying.hasOffsetFunction() || Orient.pointable(flying);
    }

    /** The rotation that turns the base pointing direction onto the velocity; {@code last} when it is nearly still. */
    static Quaternionf rotationFor(Vector3fc pointing, Vec3 velocity, Quaternionf last) {
        double length = velocity.length();
        if (length < Orient.STILL_SPEED) {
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

    /**
     * Gives a thrown block its display if it wants one ({@link #wanted}: column-offset or pointable).
     * Call before the falling block is added to the level, so its spawn packet is already the hidden
     * one. Does nothing for any other block.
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
        if (shown != null && (shown.gone() || shown.display().level() != entity.level())) {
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
        Quaternionf rotation = rotationFor(pointing, entity.getDeltaMovement(), state.sentRotation());
        if (turned(state.sentRotation(), rotation)) {
            ((DisplayInvoker) display).throwableBlocks$setTransformation(pose(rotation));
            state.setPointing(pointing, rotation);
        }
    }

    /**
     * Called at the start of a display's tick (maybe on a worker thread): one whose falling block is
     * gone, or no longer points back at it, is queued to be discarded. Never discarded right here,
     * inside its own tick.
     */
    public static void checkOwner(Entity display, Entity owner) {
        if (display instanceof Display.BlockDisplay blockDisplay) {
            ThrownState state = owner instanceof ThrownEntity thrown ? thrown.throwableBlocks$thrown() : null;
            checkOwner(new EntityShown(blockDisplay), owner.isRemoved(), state);
        }
    }

    static void checkOwner(Shown display, boolean ownerRemoved, @Nullable ThrownState state) {
        boolean showsThis = state != null && display.sameAs(state.display());
        if (ownerRemoved && showsThis) {
            // Its block went without letting go of it: let go now, so nothing takes it for the live one.
            release(state);
        } else if (ownerRemoved || !showsThis) {
            PENDING.add(display);
        }
    }

    /**
     * Lets go of this block's display, if it has one: the block forgets it at once and it is queued
     * to be discarded at the end of the tick ({@link #drain}). Safe from any thread, inside any
     * callback, any number of times.
     */
    public static void release(ThrownState state) {
        Shown shown = state.takeDisplay();
        SHOWN.remove(state);
        if (shown != null) {
            PENDING.add(shown);
        }
    }

    /**
     * Discards every queued display, each once, skipping those already gone. Server thread only, at
     * a safe point (end of the server tick, server stopping), never from inside an entity callback.
     */
    public static void drain() {
        if (PENDING.isEmpty() || !DRAINING.compareAndSet(false, true)) {
            return;
        }
        try {
            for (Shown shown : PENDING) {
                if (PENDING.remove(shown) && !shown.gone()) {
                    shown.remove();
                }
            }
        } finally {
            DRAINING.set(false);
        }
    }

    /** A copy of {@link #SHOWN}, taken under its lock, to loop over. */
    private static List<ThrownState> shownNow() {
        synchronized (SHOWN) {
            return new ArrayList<>(SHOWN);
        }
    }

    /** A chunk is unloading: let go of every display still in it (discarded at the end of the tick). */
    public static void releaseChunk(ServerLevel level, ChunkAccess chunk) {
        releaseChunk(level, chunk.getPos());
    }

    static void releaseChunk(Object level, ChunkPos chunk) {
        for (ThrownState state : shownNow()) {
            Shown shown = state.display();
            if (shown == null) {
                SHOWN.remove(state);
            } else if (shown.level() == level && new ChunkPos(shown.chunkX(), shown.chunkZ()).equals(chunk)) {
                release(state);
            }
        }
    }

    /** The server is stopping (before the worlds save): let go of every display and discard the queue. */
    public static void releaseAll() {
        for (ThrownState state : shownNow()) {
            release(state);
        }
        SHOWN.clear();
        drain();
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
        public boolean gone() {
            return display.isRemoved() || !(display.level() instanceof ServerLevel);
        }

        @Override
        public void remove() {
            display.discard();
        }

        @Override
        public boolean sameAs(@Nullable Shown other) {
            return other instanceof EntityShown e && e.display == display;
        }

        // Same display, same entry in PENDING (Entity's own equals is not relied on).
        @Override
        public boolean equals(Object other) {
            return other instanceof EntityShown e && e.display == display;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(display);
        }
    }
}
