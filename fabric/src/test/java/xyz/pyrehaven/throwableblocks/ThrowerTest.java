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
    void theTntSwitchesPickTheMode() {
        assertEquals(Thrower.TntMode.HELD_FUSE_IMPACT, Thrower.tntMode(true, true));
        assertEquals(Thrower.TntMode.FUSE_AND_IMPACT, Thrower.tntMode(false, true));
        assertEquals(Thrower.TntMode.FUSE_ONLY, Thrower.tntMode(false, false));
        assertEquals(Thrower.TntMode.PLAIN_BLOCK, Thrower.tntMode(true, false));
        Config defaults = Config.defaults();
        assertEquals(Thrower.TntMode.HELD_FUSE_IMPACT,
                Thrower.tntMode(defaults.disableTntFuse(), defaults.tntExplodeOnImpact()), "the default");
    }

    @Test
    void whatEachTntModeDoes() {
        assertTrue(Thrower.TntMode.HELD_FUSE_IMPACT.primed());
        assertTrue(Thrower.TntMode.HELD_FUSE_IMPACT.explodesOnImpact());
        assertTrue(Thrower.TntMode.HELD_FUSE_IMPACT.fuseHeld());
        assertTrue(Thrower.TntMode.FUSE_AND_IMPACT.primed());
        assertTrue(Thrower.TntMode.FUSE_AND_IMPACT.explodesOnImpact());
        assertFalse(Thrower.TntMode.FUSE_AND_IMPACT.fuseHeld());
        assertTrue(Thrower.TntMode.FUSE_ONLY.primed());
        assertFalse(Thrower.TntMode.FUSE_ONLY.explodesOnImpact(), "no impact or entity-hit trigger");
        assertFalse(Thrower.TntMode.FUSE_ONLY.fuseHeld());
        assertFalse(Thrower.TntMode.PLAIN_BLOCK.primed(), "a plain falling TNT block");
        assertFalse(Thrower.TntMode.PLAIN_BLOCK.explodesOnImpact());
        assertFalse(Thrower.TntMode.PLAIN_BLOCK.fuseHeld());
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

    @Test
    void anvilsAndOtherHardBlocksTurnOnVanillaFallingBlockDamage() {
        // Vanilla only chips a landing anvil when the falling block hurts entities, so this must stay on.
        for (var block : java.util.List.of(Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL)) {
            Throwables.Kind kind = Throwables.Kind.of(block);
            assertTrue(Thrower.hurtsEntities(kind), block.toString());
            assertEquals(2.0, kind.damagePerBlock(), 1e-12);
            assertEquals(40, kind.maxDamage());
        }
        assertTrue(Thrower.hurtsEntities(Throwables.Kind.of(Blocks.POINTED_DRIPSTONE)));
        assertTrue(Thrower.hurtsEntities(Throwables.Kind.of(Blocks.STONE)));
        for (var block : java.util.List.of(Blocks.SAND, Blocks.GRAVEL, Blocks.SLIME_BLOCK, Blocks.HONEY_BLOCK,
                Blocks.TNT, Blocks.END_ROD)) {
            assertFalse(Thrower.hurtsEntities(Throwables.Kind.of(block)), block.toString());
        }
    }
}
