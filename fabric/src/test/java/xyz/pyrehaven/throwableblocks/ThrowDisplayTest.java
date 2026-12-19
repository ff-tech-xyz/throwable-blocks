package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The display rules (column-offset and pointable blocks): what it shows, how it turns, and that cleanup leaves nothing. */
final class ThrowDisplayTest {
    private static final UUID OWNER = UUID.randomUUID();
    private static final Object OVERWORLD = new Object();
    private static final Object NETHER = new Object();

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The tracked set and the queue are global: every test ends with both empty. */
    @AfterEach
    void clear() {
        ThrowDisplay.releaseAll();
        assertTrue(ThrowDisplay.PENDING.isEmpty(), "releaseAll drains the queue");
    }

    @Test
    void offsetBlocksAndPointableBlocksGetADisplay() {
        assertTrue(ThrowDisplay.wanted(Blocks.POINTED_DRIPSTONE.defaultBlockState()));
        assertTrue(ThrowDisplay.wanted(flying(Blocks.POINTED_DRIPSTONE, new Vec3(0.3, 0.2, 0.9))));
        assertTrue(ThrowDisplay.wanted(Blocks.POPPY.defaultBlockState()), "flowers are offset too");
        for (Block block : List.of(Blocks.END_ROD, Blocks.OAK_LOG, Blocks.ANVIL, Blocks.OBSERVER, Blocks.IRON_CHAIN)) {
            assertTrue(ThrowDisplay.wanted(block.defaultBlockState()), block + " points, so it turns");
        }
        for (Block block : List.of(Blocks.SAND, Blocks.TNT, Blocks.GLOWSTONE, Blocks.SLIME_BLOCK, Blocks.HONEY_BLOCK,
                Blocks.GRAVEL)) {
            assertFalse(ThrowDisplay.wanted(flying(block, new Vec3(0.3, 0.2, 0.9))), block.toString());
        }
    }

    @Test
    void theDisplayShowsTheThrownStateDryCentredOnTheBlock() {
        BlockState flying = flying(Blocks.POINTED_DRIPSTONE, new Vec3(-0.7, 0.4, 0.1));
        BlockState shown = ThrowDisplay.shownState(flying);
        assertEquals(flying, shown);
        assertTrue(shown.is(Blocks.POINTED_DRIPSTONE));
        assertEquals(Direction.UP, shown.getValue(BlockStateProperties.VERTICAL_DIRECTION), "a flat throw keeps it");
        assertFalse(shown.getValue(BlockStateProperties.WATERLOGGED));
        BlockState wet = flying.setValue(BlockStateProperties.WATERLOGGED, true);
        assertEquals(flying, ThrowDisplay.shownState(wet), "never waterlogged");
        // A state without waterlogged is shown exactly as it flies.
        BlockState poppy = Blocks.POPPY.defaultBlockState();
        assertSame(poppy, ThrowDisplay.shownState(poppy));
        Vector3f still = ThrowDisplay.translationFor(new Quaternionf());
        assertEquals(-0.5F, still.x(), 1e-6F);
        assertEquals(0.0F, still.y(), 1e-6F);
        assertEquals(-0.5F, still.z(), 1e-6F);
        assertEquals("throwableblocks_display", ThrowDisplay.TAG);
        assertTrue(ThrowDisplay.TELEPORT_TICKS >= 1 && ThrowDisplay.TELEPORT_TICKS <= 3);
    }

    @Test
    void anOffsetBlockWithADirectionIsShownTurned() {
        // Every vanilla block that would get a display shows its own turned state, any property it has.
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState flying = flying(block, new Vec3(0.9, -0.2, 0.3));
            if (ThrowDisplay.wanted(flying)) {
                BlockState shown = ThrowDisplay.shownState(flying);
                assertSame(block, shown.getBlock());
                for (var property : flying.getProperties()) {
                    if (property != BlockStateProperties.WATERLOGGED) {
                        assertEquals(flying.getValue(property), shown.getValue(property), block + " " + property);
                    }
                }
            }
        }
    }

    private static final Vector3f UP = new Vector3f(0, 1, 0);

    private static Vector3f turned(Vector3f pointing, Vec3 velocity) {
        return new Vector3f(pointing).rotate(ThrowDisplay.rotationFor(pointing, velocity, new Quaternionf()));
    }

    private static void assertPoints(Vector3f expected, Vector3f actual) {
        assertEquals(expected.x(), actual.x(), 1e-5F, actual.toString());
        assertEquals(expected.y(), actual.y(), 1e-5F, actual.toString());
        assertEquals(expected.z(), actual.z(), 1e-5F, actual.toString());
    }

    @Test
    void theRotationTurnsTheBasePoseOntoTheVelocity() {
        assertPoints(UP, turned(UP, new Vec3(0, 0.7, 0)));
        assertPoints(new Vector3f(0, -1, 0), turned(UP, new Vec3(0, -0.4, 0)));
        assertPoints(new Vector3f(1, 0, 0), turned(UP, new Vec3(1.2, 0, 0)));
        assertPoints(new Vector3f(0, 0, -1), turned(UP, new Vec3(0, 0, -0.3)));
        float diagonal = (float) Math.sqrt(0.5);
        assertPoints(new Vector3f(diagonal, -diagonal, 0), turned(UP, new Vec3(0.8, -0.8, 0)));
        assertPoints(new Vector3f(0, diagonal, diagonal), turned(UP, new Vec3(0, 0.5, 0.5)));
        // A horizontal base (an anvil facing north) turns the same way.
        assertPoints(new Vector3f(0, -1, 0), turned(new Vector3f(0, 0, -1), new Vec3(0, -1, 0)));
        assertPoints(new Vector3f(0, 0, 1), turned(new Vector3f(0, 0, -1), new Vec3(0, 0, 0.5)));
        // Rotations are unit quaternions.
        Quaternionf q = ThrowDisplay.rotationFor(UP, new Vec3(0.3, -0.9, 0.2), new Quaternionf());
        assertEquals(1.0F, q.x() * q.x() + q.y() * q.y() + q.z() * q.z() + q.w() * q.w(), 1e-5F);
    }

    @Test
    void aNearlyStillBlockKeepsItsLastRotation() {
        Quaternionf last = new Quaternionf().rotateX(0.7F);
        assertSame(last, ThrowDisplay.rotationFor(UP, Vec3.ZERO, last));
        assertSame(last, ThrowDisplay.rotationFor(UP, new Vec3(0.004, -0.004, 0), last));
        assertNotSame(last, ThrowDisplay.rotationFor(UP, new Vec3(0.2, 0, 0), last));
    }

    @Test
    void theBlockCentreStaysOnTheEntityWhateverTheRotation() {
        for (Vec3 velocity : List.of(new Vec3(0, 1, 0), new Vec3(0, -1, 0), new Vec3(1, 0, 0), new Vec3(1, -1, 0),
                new Vec3(-0.3, -0.9, 0.5), new Vec3(0, 0, 1))) {
            Quaternionf rotation = ThrowDisplay.rotationFor(UP, velocity, new Quaternionf());
            Vector3f centre = new Vector3f(0.5F, 0.5F, 0.5F).rotate(rotation).add(ThrowDisplay.translationFor(rotation));
            assertPoints(new Vector3f(0, 0.5F, 0), centre);
        }
    }

    @Test
    void aTurnUnderADegreeIsNotSent() {
        Quaternionf sent = new Quaternionf();
        assertFalse(ThrowDisplay.turned(sent, new Quaternionf().rotateX((float) Math.toRadians(0.5))));
        assertTrue(ThrowDisplay.turned(sent, new Quaternionf().rotateX((float) Math.toRadians(1.5))));
        assertFalse(ThrowDisplay.turned(sent, new Quaternionf(sent).mul(new Quaternionf(0, 0, 0, -1))), "q and -q are the same turn");
        assertTrue(ThrowDisplay.TURN_TICKS >= 1 && ThrowDisplay.TURN_TICKS <= 3);
    }

    private static BlockState flying(Block block, Vec3 flight) {
        return Orient.toFlight(block.defaultBlockState(), flight);
    }

    @Test
    void releaseAllRemovesEveryDisplay() {
        List<FakeShown> displays = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            FakeShown display = new FakeShown(OVERWORLD, i, 0);
            track(new ThrownState(OWNER, 0), display);
            displays.add(display);
        }
        assertEquals(5, ThrowDisplay.SHOWN.size());
        ThrowDisplay.releaseAll();
        assertEquals(0, ThrowDisplay.SHOWN.size());
        for (FakeShown display : displays) {
            assertEquals(1, display.removed.get());
        }
    }

    @Test
    void releasingTwiceRemovesOnce() {
        ThrownState state = new ThrownState(OWNER, 0);
        FakeShown display = new FakeShown(OVERWORLD, 0, 0);
        track(state, display);
        assertTrue(ThrowDisplay.shown(state));
        ThrowDisplay.release(state);
        assertNull(state.display());
        assertFalse(ThrowDisplay.shown(state));
        assertEquals(0, ThrowDisplay.SHOWN.size());
        ThrowDisplay.release(state);
        ThrowDisplay.drain();
        assertEquals(1, display.removed.get());
        ThrowDisplay.drain();
        assertEquals(1, display.removed.get(), "a second drain has nothing left");
        assertEquals(0, ThrowDisplay.SHOWN.size());
        // A block that never had one is fine too.
        ThrowDisplay.release(new ThrownState(OWNER, 0));
    }

    @Test
    void aChunkUnloadOnlyRemovesDisplaysInThatChunkAndLevel() {
        FakeShown here = new FakeShown(OVERWORLD, 2, 3);
        FakeShown nextDoor = new FakeShown(OVERWORLD, 3, 3);
        FakeShown otherLevel = new FakeShown(NETHER, 2, 3);
        ThrownState hereState = new ThrownState(OWNER, 0);
        track(hereState, here);
        track(new ThrownState(OWNER, 0), nextDoor);
        track(new ThrownState(OWNER, 0), otherLevel);
        ThrowDisplay.releaseChunk(OVERWORLD, new ChunkPos(2, 3));
        assertNull(hereState.display(), "let go of at once");
        assertEquals(0, here.removed.get(), "but only discarded when the queue drains");
        ThrowDisplay.drain();
        assertEquals(1, here.removed.get());
        assertNull(hereState.display());
        assertEquals(0, nextDoor.removed.get());
        assertEquals(0, otherLevel.removed.get());
        assertEquals(2, ThrowDisplay.SHOWN.size());
    }

    @Test
    void releaseOnlyQueuesTheDisplayDrainDiscardsIt() {
        // The deadlock fix: release runs inside removal and ticking-end callbacks, so it must not discard.
        ThrownState state = new ThrownState(OWNER, 0);
        FakeShown display = new FakeShown(OVERWORLD, 0, 0);
        track(state, display);
        ThrowDisplay.release(state);
        assertEquals(0, display.removed.get(), "not discarded inside release");
        assertNull(state.display(), "the block forgets it at once");
        assertFalse(ThrowDisplay.SHOWN.contains(state));
        assertTrue(ThrowDisplay.PENDING.contains(display));
        ThrowDisplay.drain();
        assertEquals(1, display.removed.get());
        assertTrue(ThrowDisplay.PENDING.isEmpty());
    }

    @Test
    void drainDiscardsEachQueuedDisplayOnce() {
        ThrownState state = new ThrownState(OWNER, 0);
        FakeShown display = new FakeShown(OVERWORLD, 0, 0);
        track(state, display);
        ThrowDisplay.release(state);
        ThrowDisplay.release(state);
        // Queued again by its own tick before the drain: still one discard.
        ThrowDisplay.checkOwner(display, true, state);
        ThrowDisplay.checkOwner(display, false, null);
        ThrowDisplay.drain();
        ThrowDisplay.drain();
        assertEquals(1, display.removed.get());
        // Queued after it is already gone (e.g. its chunk unloaded it): skipped.
        FakeShown gone = new FakeShown(OVERWORLD, 0, 0);
        gone.gone = true;
        ThrowDisplay.checkOwner(gone, true, null);
        ThrowDisplay.drain();
        assertEquals(0, gone.removed.get());
        assertTrue(ThrowDisplay.PENDING.isEmpty());
    }

    @Test
    void checkOwnerQueuesRatherThanRemoves() {
        ThrownState state = new ThrownState(OWNER, 0);
        FakeShown live = new FakeShown(OVERWORLD, 0, 0);
        FakeShown stale = new FakeShown(OVERWORLD, 0, 0);
        track(state, live);
        // The live display of a live block stays.
        ThrowDisplay.checkOwner(live, false, state);
        assertFalse(ThrowDisplay.PENDING.contains(live));
        assertSame(live, state.display());
        // An old display its block no longer points at is queued, not removed.
        ThrowDisplay.checkOwner(stale, false, state);
        assertEquals(0, stale.removed.get());
        assertTrue(ThrowDisplay.PENDING.contains(stale));
        assertSame(live, state.display(), "the live one is untouched");
        // A display whose block is gone is queued, and its block lets go of it.
        ThrowDisplay.checkOwner(live, true, state);
        assertEquals(0, live.removed.get());
        assertNull(state.display());
        assertFalse(ThrowDisplay.SHOWN.contains(state));
        ThrowDisplay.drain();
        assertEquals(1, live.removed.get());
        assertEquals(1, stale.removed.get());
    }

    @Test
    void aQueuedDisplayIsNeverTakenForTheLiveOne() {
        // The block stops ticking (display let go of), then ticks again and gets a fresh display before the drain.
        ThrownState state = new ThrownState(OWNER, 0);
        FakeShown old = new FakeShown(OVERWORLD, 0, 0);
        track(state, old);
        ThrowDisplay.release(state);
        assertFalse(ThrowDisplay.shown(state), "follow sees no display and attaches a new one");
        FakeShown fresh = new FakeShown(OVERWORLD, 0, 0);
        track(state, fresh);
        // The old one's tick still runs once before the drain: it no longer shows the block, so it stays queued.
        ThrowDisplay.checkOwner(old, false, state);
        ThrowDisplay.drain();
        assertEquals(1, old.removed.get());
        assertEquals(0, fresh.removed.get());
        assertSame(fresh, state.display());
        assertTrue(ThrowDisplay.SHOWN.contains(state));
    }

    @Test
    void concurrentQueueingLosesNothingAndDiscardsNothingTwice() throws Exception {
        int threads = 8;
        int perThread = 500;
        List<List<FakeShown>> made = new ArrayList<>();
        List<List<ThrownState>> states = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            List<FakeShown> displays = new ArrayList<>();
            List<ThrownState> mine = new ArrayList<>();
            for (int i = 0; i < perThread; i++) {
                FakeShown display = new FakeShown(OVERWORLD, i, t);
                ThrownState state = new ThrownState(OWNER, 0);
                track(state, display);
                displays.add(display);
                mine.add(state);
            }
            made.add(displays);
            states.add(mine);
        }
        ExecutorService pool = Executors.newFixedThreadPool(threads + 1);
        try {
            CountDownLatch start = new CountDownLatch(1);
            AtomicBoolean queueing = new AtomicBoolean(true);
            List<Future<?>> work = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                List<FakeShown> displays = made.get(t);
                List<ThrownState> mine = states.get(t);
                // Each display is let go of from two places at once, like release and its own tick racing.
                List<ThrownState> theirs = states.get((t + 1) % threads);
                work.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < perThread; i++) {
                        ThrowDisplay.release(mine.get(i));
                        ThrowDisplay.release(theirs.get(i));
                        ThrowDisplay.checkOwner(displays.get(i), true, null);
                    }
                    return null;
                }));
            }
            // A drain running all the while (only one runs at a time; the rest return at once).
            Future<?> drains = pool.submit(() -> {
                start.await();
                while (queueing.get()) {
                    ThrowDisplay.drain();
                }
                return null;
            });
            start.countDown();
            for (Future<?> f : work) {
                f.get(30, TimeUnit.SECONDS);
            }
            queueing.set(false);
            drains.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        ThrowDisplay.drain();
        assertTrue(ThrowDisplay.PENDING.isEmpty());
        assertTrue(ThrowDisplay.SHOWN.isEmpty());
        for (List<FakeShown> displays : made) {
            for (FakeShown display : displays) {
                assertEquals(1, display.removed.get(), "each display discarded exactly once");
            }
        }
    }

    /** Tracks a fake display the way attach tracks a real one. */
    private static void track(ThrownState state, ThrowDisplay.Shown shown) {
        state.setDisplay(shown);
        ThrowDisplay.SHOWN.add(state);
    }

    /** A display that only counts how often it was removed. */
    private static final class FakeShown implements ThrowDisplay.Shown {
        private final Object level;
        private final int chunkX;
        private final int chunkZ;
        final AtomicInteger removed = new AtomicInteger();
        volatile boolean gone;

        FakeShown(Object level, int chunkX, int chunkZ) {
            this.level = level;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }

        @Override
        public Object level() {
            return level;
        }

        @Override
        public int chunkX() {
            return chunkX;
        }

        @Override
        public int chunkZ() {
            return chunkZ;
        }

        @Override
        public boolean gone() {
            return gone;
        }

        @Override
        public void remove() {
            removed.incrementAndGet();
            gone = true;
        }
    }
}
