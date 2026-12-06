package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ThrowerTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void withSneakToThrowOffEveryRightClickThrows() {
        assertTrue(Thrower.mayThrow(false, false));
        assertTrue(Thrower.mayThrow(false, true));
    }

    @Test
    void withSneakToThrowOnOnlySneakingThrows() {
        assertFalse(Thrower.mayThrow(true, false));
        assertTrue(Thrower.mayThrow(true, true));
    }

    @Test
    void thrownDripstoneIsATipPointingDown() {
        BlockState flying = Thrower.fallingState(Blocks.POINTED_DRIPSTONE);
        assertTrue(flying.is(Blocks.POINTED_DRIPSTONE));
        assertEquals(Direction.DOWN, flying.getValue(BlockStateProperties.VERTICAL_DIRECTION));
        assertEquals("tip", named(flying, "thickness"));
    }

    @Test
    void otherBlocksFlyAsTheyAre() {
        assertSame(Blocks.SAND.defaultBlockState(), Thrower.fallingState(Blocks.SAND));
        assertSame(Blocks.ANVIL.defaultBlockState(), Thrower.fallingState(Blocks.ANVIL));
        // Unknown property or value names change nothing.
        BlockState sand = Blocks.SAND.defaultBlockState();
        assertSame(sand, Thrower.withNamed(sand, "thickness", "tip"));
        BlockState drip = Blocks.POINTED_DRIPSTONE.defaultBlockState();
        assertSame(drip, Thrower.withNamed(drip, "thickness", "not_a_thickness"));
    }

    /** A property's value as saved (e.g. "tip"), looked up by the property's saved name. */
    static String named(BlockState state, String property) {
        Property<?> found = state.getBlock().getStateDefinition().getProperty(property);
        assertNotNull(found, property);
        return nameOf(state, found);
    }

    private static <T extends Comparable<T>> String nameOf(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
}
