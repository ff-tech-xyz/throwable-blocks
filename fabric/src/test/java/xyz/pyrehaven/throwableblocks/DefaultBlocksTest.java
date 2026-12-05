package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DefaultBlocksTest {
    private static Map<String, Config.BlockSettings> defaults;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        defaults = DefaultBlocks.vanilla();
    }

    @Test
    void everyFullVanillaBlockAndEveryFallingBlockButScaffoldingIsListed() {
        for (Block block : BuiltInRegistries.BLOCK) {
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            boolean holdable = block.asItem() instanceof BlockItem && block.defaultDestroyTime() >= 0;
            boolean full = block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (holdable && (full || block instanceof Fallable) && block != Blocks.SCAFFOLDING) {
                assertTrue(defaults.containsKey(id), id + " should be listed");
            }
        }
        assertTrue(defaults.size() > 400, "only " + defaults.size());
        assertTrue(defaults.values().stream().allMatch(Config.BlockSettings::throwable));
    }

    @Test
    void awkwardAndUnbreakableBlocksAreLeftOut() {
        int checked = 0;
        for (String name : List.of("scaffolding", "oak_door", "torch", "red_bed", "white_bed", "stone_slab", "rail",
                "oak_sign", "lever", "bedrock", "barrier", "command_block")) {
            Identifier id = Identifier.parse("minecraft:" + name);
            if (BuiltInRegistries.BLOCK.containsKey(id)) {
                checked++;
                assertFalse(defaults.containsKey(id.toString()), name);
            }
        }
        assertTrue(checked >= 8, "only " + checked + " of the awkward blocks exist");
    }

    @Test
    void materialsGetTheRightFeel() {
        assertHeavy("stone", "cobblestone", "stone_bricks", "white_concrete", "white_terracotta", "sandstone",
                "obsidian", "iron_block", "gold_block", "diamond_block", "copper_block", "netherite_block", "deepslate");
        assertWeight(1.5, "oak_planks", "oak_log", "pumpkin");
        assertWeight(1.0, "sand", "dirt", "grass_block", "glass", "oak_leaves", "white_wool", "ice", "slime_block");
        assertEquals(3.0, get("anvil").weight());
        assertEquals(0.05, get("white_wool").bouncy());
        assertEquals(0.05, get("hay_block").bouncy());
        assertEquals(0.05, get("oak_leaves").bouncy());
        assertEquals(0.15, get("stone").bouncy());
        assertEquals(0.8, get("slime_block").bouncy());
        assertTrue(get("honey_block").sticky());
        assertFalse(get("slime_block").sticky());
        assertFalse(get("sand").heavy());
    }

    @Test
    void damageAndShatteringAreVanillas() {
        for (String anvil : List.of("anvil", "chipped_anvil", "damaged_anvil")) {
            assertEquals(2.0, get(anvil).damagePerBlock(), anvil); // AnvilBlock
            assertEquals(40, get(anvil).maxDamage(), anvil);
        }
        for (String spike : List.of("pointed_dripstone", "sulfur_spike")) {
            assertEquals(6.0, get(spike).damagePerBlock(), spike); // one-block stalactite
            assertTrue(get(spike).shatters(), spike);
        }
        defaults.forEach((id, settings) -> {
            if (!id.contains("anvil") && !id.endsWith("pointed_dripstone") && !id.endsWith("sulfur_spike")) {
                assertEquals(0.0, settings.damagePerBlock(), id + " doesn't hurt in vanilla");
                assertFalse(settings.shatters(), id);
            }
        });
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
        assertEquals(Blocks.SAND.defaultBlockState(), Thrower.fallingState(Blocks.SAND));
    }

    @Test
    void listDecidesWhatIsThrowableAndUnlistedBlocksArePlainSurfaces() {
        ThrowableList.rebuild(Config.parse("""
                { "blocks": { "minecraft:sand": {}, "minecraft:slime_block": { "bouncy": 0.8, "throwable": false },
                  "examplemod:not_a_block": {} } }
                """, Config::defaults));
        assertNotNull(ThrowableList.throwable(Blocks.SAND));
        assertNull(ThrowableList.throwable(Blocks.SLIME_BLOCK));
        assertEquals(0.8, ThrowableList.surface(Blocks.SLIME_BLOCK).bouncy());
        assertNull(ThrowableList.throwable(Blocks.GRAVEL));
        assertEquals(Config.BlockSettings.DEFAULT, ThrowableList.surface(Blocks.GRAVEL));
        ThrowableList.rebuild(Config.defaults());
        assertNotNull(ThrowableList.throwable(Blocks.GRAVEL));
        assertNotNull(ThrowableList.throwable(Blocks.STONE));
    }

    private static Config.BlockSettings get(String name) {
        Config.BlockSettings settings = defaults.get("minecraft:" + name);
        assertNotNull(settings, name + " missing");
        return settings;
    }

    private static void assertHeavy(String... names) {
        for (String name : names) {
            assertTrue(get(name).heavy(), name + " should be heavy");
        }
    }

    private static void assertWeight(double weight, String... names) {
        for (String name : names) {
            assertEquals(weight, get(name).weight(), name);
        }
    }
}
