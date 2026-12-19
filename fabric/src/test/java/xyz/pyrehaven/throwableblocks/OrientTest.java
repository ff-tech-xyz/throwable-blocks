package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Turning a thrown block to its flight, from its own properties. */
final class OrientTest {
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 DOWN = new Vec3(0, -1, 0);
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private static final List<Vec3> FLIGHTS = List.of(EAST, DOWN, UP, SOUTH, new Vec3(-1, 0, 0), new Vec3(0, 0, -1),
            new Vec3(0.8, 0.6, 0), new Vec3(0.3, 0.9, 0.3), new Vec3(-0.5, 0.1, 0.7), new Vec3(0.6, -0.5, -0.62),
            new Vec3(1, 1.2, 0.9), new Vec3(0.1, 1, 0.2), new Vec3(-0.01, -0.3, 0.02));

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void spikesPointAlongTheFlightLikeAnyOtherDirection() {
        for (BlockState spike : spikes()) {
            BlockState down = Orient.toFlight(spike, DOWN);
            assertEquals(Direction.DOWN, down.getValue(BlockStateProperties.VERTICAL_DIRECTION), spike.toString());
            assertEquals(Direction.DOWN, Orient.toFlight(spike, new Vec3(0.9, -0.2, 0.3))
                    .getValue(BlockStateProperties.VERTICAL_DIRECTION), "a slightly downward throw");
            assertEquals(Direction.UP, Orient.toFlight(down, UP).getValue(BlockStateProperties.VERTICAL_DIRECTION));
            assertEquals(Direction.UP, Orient.toFlight(down, new Vec3(-0.5, 0.1, 0.7))
                    .getValue(BlockStateProperties.VERTICAL_DIRECTION), "a slightly upward throw");
            // A flat throw ties up and down: it keeps what it had, like a horizontal facing thrown straight up.
            assertSame(spike, Orient.toFlight(spike, EAST));
            assertSame(down, Orient.toFlight(down, SOUTH));
            for (Vec3 flight : FLIGHTS) {
                BlockState turned = Orient.toFlight(spike, flight);
                assertEquals(ThrowerTest.named(spike, "thickness"), ThrowerTest.named(turned, "thickness"),
                        "thickness left at the default");
                assertFalse(turned.getValue(BlockStateProperties.WATERLOGGED), "waterlogged left as it is");
            }
        }
    }

    /** Pointed dripstone and the sulfur spike (26.2 on, so looked up by id). */
    private static List<BlockState> spikes() {
        return java.util.stream.Stream.of("pointed_dripstone", "sulfur_spike")
                .map(net.minecraft.resources.Identifier::withDefaultNamespace)
                .map(id -> BuiltInRegistries.BLOCK.getValue(id).defaultBlockState())
                .toList();
    }

    @Test
    void logsAndChainsLieAlongTheFlight() {
        for (Block block : List.of(Blocks.OAK_LOG, Blocks.IRON_CHAIN, Blocks.BASALT)) {
            BlockState state = block.defaultBlockState();
            assertEquals(Direction.Axis.X, axis(state, EAST), block.toString());
            assertEquals(Direction.Axis.Y, axis(state, DOWN), block.toString());
            assertEquals(Direction.Axis.Y, axis(state, UP), block.toString());
            assertEquals(Direction.Axis.Z, axis(state, SOUTH), block.toString());
            assertEquals(Direction.Axis.X, axis(state, new Vec3(0.8, 0.6, 0)));
            assertEquals(Direction.Axis.Y, axis(state, new Vec3(0.3, 0.9, 0.3)));
            assertEquals(Direction.Axis.Z, axis(state, new Vec3(-0.5, 0.1, 0.7)));
            assertEquals(Direction.Axis.Z, axis(state, new Vec3(0.6, -0.5, -0.62)));
        }
        // A waterlogged chain stays waterlogged.
        BlockState wet = Blocks.IRON_CHAIN.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        assertTrue(Orient.toFlight(wet, EAST).getValue(BlockStateProperties.WATERLOGGED));
    }

    @Test
    void aHorizontalAxisTakesTheNextBestWhenTheFlightIsMostlyUp() {
        BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState();
        assertFalse(BlockStateProperties.HORIZONTAL_AXIS.getPossibleValues().contains(Direction.Axis.Y));
        assertEquals(Direction.Axis.X, axis(portal, EAST));
        assertEquals(Direction.Axis.Z, axis(portal, SOUTH));
        assertEquals(Direction.Axis.Z, axis(portal, new Vec3(0.1, 1, 0.3)), "Y isn't allowed: Z is next");
        assertEquals(Direction.Axis.X, axis(portal, new Vec3(-0.4, -1, 0.2)), "Y isn't allowed: X is next");
        // Straight up ties X and Z: it keeps what it had.
        assertSame(portal, Orient.toFlight(portal, UP));
        BlockState alongZ = portal.setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z);
        assertSame(alongZ, Orient.toFlight(alongZ, UP));
    }

    @Test
    void sixWayFacingBlocksFaceTheFlight() {
        for (Block block : List.of(Blocks.PISTON, Blocks.DISPENSER, Blocks.OBSERVER, Blocks.END_ROD)) {
            for (Direction direction : Direction.values()) {
                Vec3 flight = new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
                assertEquals(direction, facing(block.defaultBlockState(), flight), block + " " + direction);
                assertEquals(Direction.getApproximateNearest(flight), facing(block.defaultBlockState(), flight));
            }
            for (Vec3 flight : FLIGHTS) {
                assertEquals(Direction.getApproximateNearest(flight), facing(block.defaultBlockState(), flight),
                        block + " " + flight);
            }
        }
    }

    @Test
    void horizontalFacingBlocksNeverFaceUpOrDown() {
        for (Block block : List.of(Blocks.ANVIL, Blocks.FURNACE)) {
            BlockState state = block.defaultBlockState();
            assertEquals(Direction.NORTH, facing(state, new Vec3(0.2, 0.9, -0.3)), block.toString());
            assertEquals(Direction.SOUTH, facing(state, new Vec3(0.6, 0.5, 0.62)), block.toString());
            assertEquals(Direction.EAST, facing(state, new Vec3(0.6, -0.9, 0.2)), block.toString());
            assertEquals(Direction.WEST, facing(state, new Vec3(-1, 0, 0)), block.toString());
            for (Vec3 flight : FLIGHTS) {
                assertTrue(facing(state, flight).getAxis().isHorizontal(), block + " " + flight);
            }
            // Straight up or down has no nearest side: it keeps the one it had.
            BlockState east = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
            assertSame(east, Orient.toFlight(east, UP));
            assertSame(east, Orient.toFlight(east, DOWN));
        }
    }

    @Test
    void aFacingThatDoesntAllowTheBestValueTakesTheClosestAllowedOne() {
        // A hopper can face down or sideways, never up.
        BlockState hopper = Blocks.HOPPER.defaultBlockState();
        assertEquals(Direction.SOUTH, facing(hopper, new Vec3(0.1, 1, 0.2)));
        assertEquals(Direction.DOWN, facing(hopper, DOWN));
        assertNotEquals(Direction.UP, facing(hopper, UP));
        assertEquals(Direction.EAST, facing(hopper, new Vec3(1, 0.2, 0)));
    }

    @Test
    void blocksWithoutADirectionAreReturnedAsTheyAre() {
        for (Block block : List.of(Blocks.SAND, Blocks.GLOWSTONE, Blocks.SLIME_BLOCK, Blocks.TNT, Blocks.DRAGON_EGG)) {
            BlockState state = block.defaultBlockState();
            for (Vec3 flight : FLIGHTS) {
                assertSame(state, Orient.toFlight(state, flight), block + " " + flight);
            }
        }
        assertSame(Blocks.OAK_LOG.defaultBlockState(), Orient.toFlight(Blocks.OAK_LOG.defaultBlockState(), Vec3.ZERO),
                "no flight, no turn");
    }

    @Test
    void everyBlockOnlyGetsValuesItsPropertiesAllow() {
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = block.defaultBlockState();
            for (Vec3 flight : FLIGHTS) {
                BlockState turned = Orient.toFlight(state, flight);
                assertSame(block, turned.getBlock());
                for (Property<?> property : turned.getProperties()) {
                    assertTrue(allowed(turned, property), block + " " + property.getName() + " at " + flight);
                    boolean turnable = property.getValueClass() == Direction.class || property.getName().equals("axis");
                    if (!turnable) {
                        assertEquals(state.getValue(property), turned.getValue(property),
                                block + " " + property.getName() + " is left alone");
                    }
                }
            }
        }
    }

    private static <T extends Comparable<T>> boolean allowed(BlockState state, Property<T> property) {
        return property.getPossibleValues().contains(state.getValue(property));
    }

    private static Direction.Axis axis(BlockState state, Vec3 flight) {
        BlockState turned = Orient.toFlight(state, flight);
        return turned.hasProperty(BlockStateProperties.AXIS) ? turned.getValue(BlockStateProperties.AXIS)
                : turned.getValue(BlockStateProperties.HORIZONTAL_AXIS);
    }

    private static Direction facing(BlockState state, Vec3 flight) {
        BlockState turned = Orient.toFlight(state, flight);
        for (Property<?> property : turned.getProperties()) {
            if (property.getName().equals("facing") && turned.getValue(property) instanceof Direction direction) {
                return direction;
            }
        }
        throw new AssertionError("no facing on " + state);
    }

    @Test
    void pointableMeansADirectionOrAxisProperty() {
        for (Block block : List.of(Blocks.END_ROD, Blocks.POINTED_DRIPSTONE, Blocks.OAK_LOG, Blocks.ANVIL, Blocks.OBSERVER,
                Blocks.IRON_CHAIN, Blocks.FURNACE, Blocks.HOPPER)) {
            assertTrue(Orient.pointable(block.defaultBlockState()), block.toString());
        }
        for (Block block : List.of(Blocks.SAND, Blocks.GRAVEL, Blocks.GLOWSTONE, Blocks.HONEY_BLOCK, Blocks.SLIME_BLOCK, Blocks.TNT)) {
            assertFalse(Orient.pointable(block.defaultBlockState()), block.toString());
        }
    }

    @Test
    void theBasePoseFacesUpOrStandsOnTheVerticalAxisWhereAllowed() {
        BlockState rod = Orient.base(Orient.toFlight(Blocks.END_ROD.defaultBlockState(), EAST));
        assertEquals(Direction.UP, rod.getValue(BlockStateProperties.FACING));
        assertEquals(Direction.UP, Orient.pointing(rod));
        BlockState log = Orient.base(Orient.toFlight(Blocks.OAK_LOG.defaultBlockState(), EAST));
        assertEquals(Direction.Axis.Y, log.getValue(BlockStateProperties.AXIS));
        assertEquals(Direction.UP, Orient.pointing(log));
        BlockState spike = Orient.base(Orient.toFlight(Blocks.POINTED_DRIPSTONE.defaultBlockState(), DOWN));
        assertEquals(Direction.UP, spike.getValue(BlockStateProperties.VERTICAL_DIRECTION));
        // Horizontal-only facings (anvils) have no up: the base keeps the block's own side, and that is what it points along.
        BlockState anvil = Orient.base(Blocks.ANVIL.defaultBlockState());
        assertEquals(Blocks.ANVIL.defaultBlockState(), anvil);
        assertEquals(anvil.getValue(BlockStateProperties.HORIZONTAL_FACING), Orient.pointing(anvil));
        // A horizontal-only axis keeps its own axis.
        BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState();
        assertSame(portal, Orient.base(portal));
        // Blocks that don't point are untouched.
        BlockState sand = Blocks.SAND.defaultBlockState();
        assertSame(sand, Orient.base(sand));
        assertEquals(null, Orient.pointing(sand));
    }

    @Test
    void itLandsFacingTheWayItWasLastMoving() {
        BlockState rod = Blocks.END_ROD.defaultBlockState();
        assertEquals(Direction.DOWN, Orient.toFlight(rod, new Vec3(0.3, -0.9, 0)).getValue(BlockStateProperties.FACING));
        assertEquals(Direction.EAST, Orient.toFlight(rod, new Vec3(1, -0.1, 0)).getValue(BlockStateProperties.FACING));
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        assertEquals(Direction.Axis.Y, Orient.toFlight(log, new Vec3(0.3, -0.9, 0)).getValue(BlockStateProperties.AXIS));
        assertEquals(Direction.Axis.X, Orient.toFlight(log, new Vec3(1, -0.1, 0)).getValue(BlockStateProperties.AXIS));
        // Turned from the base pose, a steeper and steeper fall ends pointing down.
        BlockState up = Orient.base(rod);
        assertEquals(Direction.DOWN, Orient.toFlight(up, new Vec3(0.5, -1.2, 0.1)).getValue(BlockStateProperties.FACING));
    }
}
