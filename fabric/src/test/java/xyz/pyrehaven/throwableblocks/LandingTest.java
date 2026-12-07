package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Two-block blocks: which ones land whole, the half they fly as, and where the other half goes. */
final class LandingTest {
    private static final BlockPos AT = new BlockPos(10, 64, -3);

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Beds by id: on 26.3 the bed fields became a colour collection. */
    private static Block bed(String name) {
        return BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(name));
    }

    @Test
    void doorsBedsAndTallPlantsAreTwoBlocks() {
        for (Block block : List.of(Blocks.OAK_DOOR, Blocks.IRON_DOOR, bed("red_bed"), bed("white_bed"), Blocks.SUNFLOWER,
                Blocks.LILAC, Blocks.ROSE_BUSH, Blocks.PEONY, Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.PITCHER_PLANT,
                Blocks.SMALL_DRIPLEAF)) {
            assertTrue(Landing.twoBlock(block.defaultBlockState()), block.toString());
            assertNull(Throwables.caveat(block), block + " lands whole, so no warning");
        }
        // Tall seagrass (water) and the pitcher crop (a crop) fly as one block, with a warning.
        for (Block block : List.of(Blocks.TALL_SEAGRASS, Blocks.PITCHER_CROP)) {
            assertFalse(Landing.twoBlock(block.defaultBlockState()), block.toString());
            assertNotNull(Throwables.caveat(block), block.toString());
            assertNull(Landing.secondCell(block.defaultBlockState(), AT));
        }
        for (Block block : List.of(Blocks.SAND, Blocks.OAK_LOG, Blocks.CHEST, Blocks.PISTON, Blocks.BIG_DRIPLEAF)) {
            assertFalse(Landing.twoBlock(block.defaultBlockState()), block.toString());
            assertNull(Landing.secondCell(block.defaultBlockState(), AT), block.toString());
        }
    }

    @Test
    void everyVanillaTwoBlockBlockIsEitherSupportedOrWarned() {
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = block.defaultBlockState();
            if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART)) {
                assertTrue(Landing.twoBlock(state) != (Throwables.caveat(block) != null), block.toString());
            }
        }
    }

    @Test
    void theOtherHalfGoesAboveOrAtTheHeadEnd() {
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        assertEquals(AT.above(), Landing.secondCell(door, AT));
        assertEquals(AT.above(), Landing.secondCell(Blocks.SUNFLOWER.defaultBlockState(), AT));
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlockState bed = bed("red_bed").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            assertEquals(AT.relative(facing), Landing.secondCell(bed, AT), facing.toString());
        }
        // Only the base half has an other half to place.
        assertNull(Landing.secondCell(door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), AT));
        assertNull(Landing.secondCell(bed("red_bed").defaultBlockState().setValue(BlockStateProperties.BED_PART, BedPart.HEAD), AT));
    }

    @Test
    void itFliesAsTheBaseHalfAndTheOtherHalfMatchesIt() {
        BlockState upper = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH).setValue(BlockStateProperties.OPEN, true);
        BlockState base = Landing.baseHalf(upper);
        assertEquals(DoubleBlockHalf.LOWER, base.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF));
        assertEquals(Direction.SOUTH, base.getValue(BlockStateProperties.HORIZONTAL_FACING));
        assertTrue(base.getValue(BlockStateProperties.OPEN), "everything else is kept");
        assertEquals(upper, Landing.otherHalf(base));
        BlockState head = bed("blue_bed").defaultBlockState().setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
        assertEquals(BedPart.FOOT, Landing.baseHalf(head).getValue(BlockStateProperties.BED_PART));
        assertEquals(head, Landing.otherHalf(Landing.baseHalf(head)));
        BlockState sand = Blocks.SAND.defaultBlockState();
        assertSame(sand, Landing.baseHalf(sand));
        // A held door item that says "upper" still flies as the lower half.
        BlockItemStateProperties held = BlockItemStateProperties.EMPTY.with(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        assertEquals(DoubleBlockHalf.LOWER, Thrower.heldState(Blocks.OAK_DOOR, held).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF));
    }

    @Test
    void aBedFacesTheWayItFliesSoItsHeadLandsAhead() {
        BlockState bed = Orient.toFlight(bed("red_bed").defaultBlockState(), new Vec3(-0.9, 0.2, 0.1));
        assertEquals(Direction.WEST, bed.getValue(BlockStateProperties.HORIZONTAL_FACING));
        assertEquals(AT.west(), Landing.secondCell(bed, AT));
        BlockState door = Orient.toFlight(Blocks.OAK_DOOR.defaultBlockState(), new Vec3(0.1, -0.3, 0.8));
        assertEquals(Direction.SOUTH, door.getValue(BlockStateProperties.HORIZONTAL_FACING));
        assertEquals(DoubleBlockHalf.LOWER, door.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF), "turning never changes the half");
    }
}
