package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DefaultBlocksTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** "Every falling block except scaffolding, plus TNT", checked against the real game. */
    @Test
    void defaultsAreEveryFallingBlockPlusTnt() {
        Set<String> expected = new TreeSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof Fallable && block != Blocks.SCAFFOLDING) {
                expected.add(BuiltInRegistries.BLOCK.getKey(block).toString());
            }
        }
        expected.add("minecraft:tnt");
        assertEquals(expected, new TreeSet<>(Config.defaults().blocks().keySet()));
        assertFalse(Config.defaults().blocks().containsKey("minecraft:scaffolding"));
    }

    @Test
    void everyDefaultBlockHasAnItemToThrow() {
        for (String id : Config.defaults().blocks().keySet()) {
            Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
            assertTrue(block.asItem() instanceof BlockItem, id + " has no block item");
        }
    }

    @Test
    void spikesFlyPointingDown() {
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = Thrower.fallingState(block);
            if (state.hasProperty(BlockStateProperties.VERTICAL_DIRECTION)) {
                assertEquals(Direction.DOWN, state.getValue(BlockStateProperties.VERTICAL_DIRECTION),
                        BuiltInRegistries.BLOCK.getKey(block).toString());
            }
        }
        assertEquals(Direction.DOWN, Thrower.fallingState(Blocks.POINTED_DRIPSTONE)
                .getValue(BlockStateProperties.VERTICAL_DIRECTION));
        assertEquals(Blocks.SAND.defaultBlockState(), Thrower.fallingState(Blocks.SAND));
    }

    @Test
    void unknownIdsAreSkippedNotFatal() {
        ThrowableList.rebuild(Config.parse(
                "{ \"blocks\": { \"minecraft:sand\": {}, \"examplemod:not_a_block\": {} } }"));
        assertNotNull(ThrowableList.settingsFor(Blocks.SAND));
        assertEquals(null, ThrowableList.settingsFor(Blocks.GRAVEL));
        ThrowableList.rebuild(Config.defaults());
        assertNotNull(ThrowableList.settingsFor(Blocks.GRAVEL));
    }
}
