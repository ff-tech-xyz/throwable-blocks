package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The light rules on a fake world: where a light may go, and that a block only ever has one. */
final class ThrowLightTest {
    private static final UUID OWNER = UUID.randomUUID();
    private final ThrowLight.Caps caps = new ThrowLight.Caps(ThrowLight.MAX_LIGHTS_GLOBAL, ThrowLight.MAX_LIGHTS_PER_PLAYER);
    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void lightsOnlyGoIntoAirOrAWaterSource() {
        assertNotNull(ThrowLight.lightFor(Blocks.AIR.defaultBlockState(), 15));
        assertNotNull(ThrowLight.lightFor(Blocks.CAVE_AIR.defaultBlockState(), 15));
        assertNotNull(ThrowLight.lightFor(Blocks.VOID_AIR.defaultBlockState(), 15));
        assertNotNull(ThrowLight.lightFor(Blocks.WATER.defaultBlockState(), 15));
        assertNull(ThrowLight.lightFor(flowingWater(), 15));
        assertNull(ThrowLight.lightFor(Blocks.LAVA.defaultBlockState(), 15));
        assertNull(ThrowLight.lightFor(Blocks.STONE.defaultBlockState(), 15));
        assertNull(ThrowLight.lightFor(Blocks.SHORT_GRASS.defaultBlockState(), 15));
        assertNull(ThrowLight.lightFor(Blocks.SNOW.defaultBlockState(), 15));
        assertNull(ThrowLight.lightFor(Blocks.BUBBLE_COLUMN.defaultBlockState(), 15));
        assertNull(ThrowLight.lightFor(Blocks.LIGHT.defaultBlockState(), 15), "another block's light");

        BlockState inAir = ThrowLight.lightFor(Blocks.AIR.defaultBlockState(), 15);
        assertNotNull(inAir);
        assertEquals(15, inAir.getValue(LightBlock.LEVEL));
        assertFalse(inAir.getValue(LightBlock.WATERLOGGED));
        BlockState inWater = ThrowLight.lightFor(Blocks.WATER.defaultBlockState(), 15);
        assertNotNull(inWater);
        assertTrue(inWater.getValue(LightBlock.WATERLOGGED));
        assertTrue(inWater.getFluidState().isSource(), "the water stays a source");
        assertNull(ThrowLight.lightFor(Blocks.LAVA.defaultBlockState(), 15));
    }

    @Test
    void movingReleasesTheOldLightBeforePlacingTheNewOne() {
        FakeCells world = new FakeCells(pos -> true);
        BlockPos a = new BlockPos(0, 64, 0);
        BlockPos b = new BlockPos(1, 64, 0);
        ThrowLight.LightHandle first = ThrowLight.move(world, null, null, a, 15, caps, OWNER);
        assertNotNull(first);
        assertEquals(1, world.lights());
        ThrowLight.LightHandle second = ThrowLight.move(world, null, first, b, 15, caps, OWNER);
        assertNotNull(second);
        assertEquals(b, second.pos());
        assertEquals(1, world.lights(), "no trail");
        assertTrue(world.get(a).isAir());
        // Old cell was cleared before the new one was written.
        assertEquals(a, world.writes.get(world.writes.size() - 2).getKey());
        assertTrue(world.writes.get(world.writes.size() - 2).getValue().isAir());
        assertEquals(b, world.writes.get(world.writes.size() - 1).getKey());
    }

    @Test
    void stayingInTheSameCellWritesNothing() {
        FakeCells world = new FakeCells(pos -> true);
        BlockPos a = new BlockPos(0, 64, 0);
        ThrowLight.LightHandle handle = ThrowLight.move(world, null, null, a, 15, caps, OWNER);
        int writes = world.writes.size();
        assertSame(handle, ThrowLight.move(world, null, handle, a, 15, caps, OWNER));
        assertEquals(writes, world.writes.size());
        assertEquals(1, world.lights());
    }

    @Test
    void aBlockedCellLeavesNoLight() {
        FakeCells world = new FakeCells(pos -> true);
        BlockPos a = new BlockPos(0, 64, 0);
        BlockPos wall = new BlockPos(1, 64, 0);
        world.set(wall, Blocks.STONE.defaultBlockState());
        ThrowLight.LightHandle handle = ThrowLight.move(world, null, null, a, 15, caps, OWNER);
        assertNull(ThrowLight.move(world, null, handle, wall, 15, caps, OWNER));
        assertEquals(0, world.lights());
        assertEquals(Blocks.STONE.defaultBlockState(), world.get(wall), "never overwritten");
        // Unloaded or out-of-bounds cells get no light either.
        FakeCells unloaded = new FakeCells(pos -> false);
        assertNull(ThrowLight.move(unloaded, null, null, a, 15, caps, OWNER));
        assertEquals(0, unloaded.lights());
    }

    @Test
    void waterComesBackAsASourceAndReplacedLightsAreLeftAlone() {
        FakeCells world = new FakeCells(pos -> true);
        BlockPos pool = new BlockPos(0, 60, 0);
        BlockPos air = new BlockPos(0, 61, 0);
        world.set(pool, Blocks.WATER.defaultBlockState());
        ThrowLight.LightHandle handle = ThrowLight.move(world, null, null, pool, 15, caps, OWNER);
        assertNotNull(handle);
        assertTrue(handle.wasWater());
        assertNotNull(ThrowLight.move(world, null, handle, air, 15, caps, OWNER));
        assertEquals(Blocks.WATER.defaultBlockState(), world.get(pool));

        // A player put a block where the light was: restoring must not touch it.
        BlockPos other = new BlockPos(5, 64, 5);
        ThrowLight.LightHandle placed = ThrowLight.move(world, null, null, other, 15, caps, OWNER);
        world.set(other, Blocks.DIRT.defaultBlockState());
        ThrowLight.restore(world, placed);
        assertEquals(Blocks.DIRT.defaultBlockState(), world.get(other));
    }

    @Test
    void capsHoldAtThirtyTwoTotalAndFourPerPlayer() {
        assertEquals(32, ThrowLight.MAX_LIGHTS_GLOBAL);
        assertEquals(4, ThrowLight.MAX_LIGHTS_PER_PLAYER);
        UUID alex = UUID.randomUUID();
        for (int i = 0; i < 4; i++) {
            assertTrue(caps.tryTake(alex));
        }
        assertFalse(caps.tryTake(alex), "5th light for one player");
        for (int player = 0; player < 7; player++) {
            UUID someone = UUID.randomUUID();
            for (int i = 0; i < 4; i++) {
                assertTrue(caps.tryTake(someone));
            }
        }
        assertEquals(32, caps.total);
        assertFalse(caps.tryTake(UUID.randomUUID()), "33rd light");
        caps.giveBack(alex);
        assertEquals(3, (int) caps.perOwner.get(alex));
        assertTrue(caps.tryTake(UUID.randomUUID()), "a released slot is free again");
    }

    @Test
    void releasingTwiceFreesTheSlotOnce() {
        FakeCells world = new FakeCells(pos -> true);
        ThrownState state = new ThrownState(OWNER, 15);
        state.setLight(ThrowLight.move(world, null, null, new BlockPos(0, 64, 0), 15, caps, OWNER));
        assertNotNull(state.light());
        assertEquals(1, caps.total);
        ThrowLight.release(state, world, caps);
        assertEquals(0, caps.total);
        assertEquals(0, world.lights());
        assertNull(state.light());
        ThrowLight.release(state, world, caps);
        assertEquals(0, caps.total);
    }

    @Test
    void overTheCapTheBlockFliesUnlit() {
        ThrowLight.Caps full = new ThrowLight.Caps(1, 1);
        FakeCells world = new FakeCells(pos -> true);
        assertNotNull(ThrowLight.move(world, null, null, new BlockPos(0, 64, 0), 15, full, OWNER));
        assertNull(ThrowLight.move(world, null, null, new BlockPos(5, 64, 0), 15, full, UUID.randomUUID()));
        assertEquals(1, world.lights());
        // Moving its own light doesn't need a second slot.
        ThrowLight.LightHandle first = new ThrowLight.LightHandle(null, new BlockPos(0, 64, 0), false, null);
        assertNotNull(ThrowLight.move(world, null, first, new BlockPos(1, 64, 0), 15, full, OWNER));
        assertEquals(1, world.lights());
    }

    private static BlockState flowingWater() {
        return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3);
    }

    /** A tiny world: everything is air unless set; records every write in order. */
    static final class FakeCells implements ThrowLight.Cells {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        final java.util.List<Map.Entry<BlockPos, BlockState>> writes = new java.util.ArrayList<>();
        private final Predicate<BlockPos> usable;

        FakeCells(Predicate<BlockPos> usable) {
            this.usable = usable;
        }

        @Override
        public BlockState get(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public void set(BlockPos pos, BlockState state) {
            blocks.put(pos.immutable(), state);
            writes.add(Map.entry(pos.immutable(), state));
        }

        @Override
        public boolean usable(BlockPos pos) {
            return usable.test(pos);
        }

        long lights() {
            return blocks.values().stream().filter(s -> s.is(Blocks.LIGHT)).count();
        }
    }
}
