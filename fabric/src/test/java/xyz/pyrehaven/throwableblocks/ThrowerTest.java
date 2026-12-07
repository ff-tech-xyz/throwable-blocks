package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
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
    void theHeldItemsBlockStateIsKept() {
        BlockItemStateProperties candles = BlockItemStateProperties.EMPTY
                .with(BlockStateProperties.CANDLES, 3).with(BlockStateProperties.LIT, true);
        BlockState held = Thrower.heldState(Blocks.CANDLE, candles);
        assertEquals(3, held.getValue(BlockStateProperties.CANDLES));
        assertTrue(held.getValue(BlockStateProperties.LIT));
        assertEquals(9, Throwables.lightLevel(held), "3 lit candles glow 9");
        BlockItemStateProperties lamp = BlockItemStateProperties.EMPTY.with(BlockStateProperties.LIT, true);
        assertEquals(15, Throwables.lightLevel(Thrower.heldState(Blocks.REDSTONE_LAMP, lamp)));
        // No component: the default state, the very same instance.
        assertSame(Blocks.CANDLE.defaultBlockState(), Thrower.heldState(Blocks.CANDLE, null));
        assertEquals(Blocks.CANDLE.defaultBlockState(), Thrower.heldState(Blocks.CANDLE, BlockItemStateProperties.EMPTY));
        // The component is applied before the turn, which leaves it alone.
        BlockState turned = Orient.toFlight(held, new Vec3(1, 0, 0));
        assertEquals(held, turned);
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
