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
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void onlyBlocksWithAPerColumnOffsetGetADisplay() {
        assertTrue(ThrowDisplay.wanted(Thrower.fallingState(Blocks.POINTED_DRIPSTONE)));
        assertTrue(ThrowDisplay.wanted(flying(Blocks.POINTED_DRIPSTONE, new Vec3(0.3, 0.2, 0.9))));
        assertTrue(ThrowDisplay.wanted(Blocks.POPPY.defaultBlockState()), "flowers are offset too");
        for (Block block : List.of(Blocks.SAND, Blocks.TNT, Blocks.ANVIL, Blocks.OAK_LOG, Blocks.GLOWSTONE,
                Blocks.SLIME_BLOCK, Blocks.GRAVEL)) {
            assertFalse(ThrowDisplay.wanted(flying(block, new Vec3(0.3, 0.2, 0.9))), block.toString());
        }
    }

    @Test
    void theDisplayShowsTheThrownStateDryCentredOnTheBlock() {
        BlockState flying = flying(Blocks.POINTED_DRIPSTONE, new Vec3(-0.7, 0.4, 0.1));
        BlockState shown = ThrowDisplay.shownState(flying);
        assertEquals(flying, shown);
        assertTrue(shown.is(Blocks.POINTED_DRIPSTONE));
        assertEquals(Direction.DOWN, shown.getValue(BlockStateProperties.VERTICAL_DIRECTION));
        assertEquals("tip", ThrowerTest.named(shown, "thickness"));
        assertFalse(shown.getValue(BlockStateProperties.WATERLOGGED));
        BlockState wet = flying.setValue(BlockStateProperties.WATERLOGGED, true);
        assertEquals(flying, ThrowDisplay.shownState(wet), "never waterlogged");
        // A state without waterlogged is shown exactly as it flies.
        BlockState poppy = Blocks.POPPY.defaultBlockState();
        assertSame(poppy, ThrowDisplay.shownState(poppy));
        assertEquals(-0.5F, ThrowDisplay.TRANSLATION.x());
        assertEquals(0.0F, ThrowDisplay.TRANSLATION.y());
        assertEquals(-0.5F, ThrowDisplay.TRANSLATION.z());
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

    private static BlockState flying(Block block, Vec3 flight) {
        return Orient.toFlight(Thrower.fallingState(block), flight);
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
