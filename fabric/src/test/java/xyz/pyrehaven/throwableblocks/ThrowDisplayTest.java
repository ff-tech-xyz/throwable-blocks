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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The display rules (blocks with a per-column offset): what it shows, hiding the real block, and that cleanup leaves nothing. */
final class ThrowDisplayTest {
    private static final UUID OWNER = UUID.randomUUID();
    private static final Object OVERWORLD = new Object();
    private static final Object NETHER = new Object();

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The tracked set is global: every test ends with it empty. */
    @AfterEach
    void clear() {
        ThrowDisplay.releaseAll();
    }

    @Test
    void theSpawnPacketSaysAirOnlyWhenADisplayDrawsIt() {
        assertEquals(0, ThrowDisplay.packetStateId(true, 1234, 0));
        assertEquals(1234, ThrowDisplay.packetStateId(false, 1234, 0));
        assertEquals(7, ThrowDisplay.packetStateId(true, 1234, 7));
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
            ThrowDisplay.track(new ThrownState(OWNER, 0), display);
            displays.add(display);
        }
        assertEquals(5, ThrowDisplay.live());
        ThrowDisplay.releaseAll();
        assertEquals(0, ThrowDisplay.live());
        for (FakeShown display : displays) {
            assertEquals(1, display.removed);
        }
    }

    @Test
    void releasingTwiceRemovesOnce() {
        ThrownState state = new ThrownState(OWNER, 0);
        FakeShown display = new FakeShown(OVERWORLD, 0, 0);
        ThrowDisplay.track(state, display);
        assertTrue(ThrowDisplay.shown(state));
        ThrowDisplay.release(state);
        assertNull(state.display());
        assertFalse(ThrowDisplay.shown(state));
        assertEquals(0, ThrowDisplay.live());
        ThrowDisplay.release(state);
        assertEquals(1, display.removed);
        assertEquals(0, ThrowDisplay.live());
        // A block that never had one is fine too.
        ThrowDisplay.release(new ThrownState(OWNER, 0));
    }

    @Test
    void aChunkUnloadOnlyRemovesDisplaysInThatChunkAndLevel() {
        FakeShown here = new FakeShown(OVERWORLD, 2, 3);
        FakeShown nextDoor = new FakeShown(OVERWORLD, 3, 3);
        FakeShown otherLevel = new FakeShown(NETHER, 2, 3);
        ThrownState hereState = new ThrownState(OWNER, 0);
        ThrowDisplay.track(hereState, here);
        ThrowDisplay.track(new ThrownState(OWNER, 0), nextDoor);
        ThrowDisplay.track(new ThrownState(OWNER, 0), otherLevel);
        ThrowDisplay.releaseChunk(OVERWORLD, new ChunkPos(2, 3));
        assertEquals(1, here.removed);
        assertNull(hereState.display());
        assertEquals(0, nextDoor.removed);
        assertEquals(0, otherLevel.removed);
        assertEquals(2, ThrowDisplay.live());
    }

    @Test
    void aDisplayWithoutItsBlockRemovesItself() {
        assertFalse(ThrowDisplay.orphaned(false, true));
        assertTrue(ThrowDisplay.orphaned(true, true), "its block is gone");
        assertTrue(ThrowDisplay.orphaned(false, false), "its block has another display or none");
        assertTrue(ThrowDisplay.orphaned(true, false));
    }

    /** A display that only counts how often it was removed. */
    private static final class FakeShown implements ThrowDisplay.Shown {
        private final Object level;
        private final int chunkX;
        private final int chunkZ;
        int removed;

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
        public void remove() {
            removed++;
        }
    }
}
