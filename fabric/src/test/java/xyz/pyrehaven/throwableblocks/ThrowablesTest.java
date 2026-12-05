package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ThrowablesTest {
    /** Falling blocks deliberately left out of the defaults. */
    private static final Set<String> EXCLUDED_FALLABLE = Set.of("minecraft:sulfur_spike");
    private static final List<String> EXPECTED = List.of("sand", "red_sand", "gravel", "suspicious_sand",
            "suspicious_gravel", "white_concrete_powder", "orange_concrete_powder", "magenta_concrete_powder",
            "light_blue_concrete_powder", "yellow_concrete_powder", "lime_concrete_powder", "pink_concrete_powder",
            "gray_concrete_powder", "light_gray_concrete_powder", "cyan_concrete_powder", "purple_concrete_powder",
            "blue_concrete_powder", "brown_concrete_powder", "green_concrete_powder", "red_concrete_powder",
            "black_concrete_powder", "anvil", "chipped_anvil", "damaged_anvil", "dragon_egg", "tnt",
            "pointed_dripstone", "slime_block", "glowstone", "sea_lantern", "ochre_froglight", "verdant_froglight",
            "pearlescent_froglight");
    private static final List<String> GLOWING = List.of("glowstone", "sea_lantern", "ochre_froglight",
            "verdant_froglight", "pearlescent_froglight");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The config is global state: every test starts and ends with the default one. */
    @AfterEach
    void resetToDefaults() {
        Config.use(Config.defaults());
    }

    @Test
    void withTheDefaultConfigExactlyTheThirtyThreeBlocksAreThrowable() {
        Config.use(Config.defaults());
        assertEquals(33, EXPECTED.size());
        Set<String> throwable = new HashSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (Throwables.throwable(block) != null) {
                throwable.add(BuiltInRegistries.BLOCK.getKey(block).getPath());
            }
        }
        assertEquals(new HashSet<>(EXPECTED), throwable);
        for (String name : List.of("stone", "dirt", "scaffolding", "honey_block", "sulfur_spike", "oak_door",
                "glass", "white_wool", "light", "water")) {
            Identifier id = Identifier.withDefaultNamespace(name);
            if (BuiltInRegistries.BLOCK.containsKey(id)) {
                assertNull(Throwables.throwable(BuiltInRegistries.BLOCK.getValue(id)), name);
            }
        }
    }

    @Test
    void everyVanillaFallingBlockIsADefaultOrDeliberatelyExcluded() {
        Set<String> defaults = Throwables.defaultKinds().keySet();
        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals("minecraft") && block instanceof Fallable) {
                assertTrue(defaults.contains(id.getPath()) || EXCLUDED_FALLABLE.contains(id.toString()),
                        id + " is a falling block but neither a default nor excluded");
            }
        }
    }

    @Test
    void weightClassesMatchTheTable() {
        for (String name : List.of("anvil", "chipped_anvil", "damaged_anvil")) {
            assertEquals(Throwables.Weight.HEAVY, kind(name).weight(), name);
        }
        for (String name : List.of("gravel", "suspicious_gravel", "dragon_egg", "tnt", "pointed_dripstone")) {
            assertEquals(Throwables.Weight.NORMAL, kind(name).weight(), name);
        }
        for (String name : List.of("sand", "red_sand", "suspicious_sand", "white_concrete_powder", "slime_block",
                "glowstone", "sea_lantern", "ochre_froglight", "verdant_froglight", "pearlescent_froglight")) {
            assertEquals(Throwables.Weight.LIGHT, kind(name).weight(), name);
        }
        assertEquals(1.2, Throwables.Weight.LIGHT.speed(), 1e-9);
        assertEquals(0.8, Throwables.Weight.NORMAL.speed(), 1e-9);
        assertEquals(0.4, Throwables.Weight.HEAVY.speed(), 1e-9);
    }

    @Test
    void damageAndShatteringAreVanillas() {
        for (String name : EXPECTED) {
            Throwables.Kind kind = kind(name);
            if (name.endsWith("anvil")) {
                assertEquals(2.0, kind.damagePerBlock(), name);
                assertEquals(40, kind.maxDamage(), name);
                assertFalse(kind.shatters(), name);
            } else if (name.equals("pointed_dripstone")) {
                assertEquals(6.0, kind.damagePerBlock());
                assertEquals(40, kind.maxDamage());
                assertTrue(kind.shatters());
            } else {
                assertEquals(0.0, kind.damagePerBlock(), name);
                assertFalse(kind.shatters(), name);
            }
        }
    }

    @Test
    void onlyTheGlowingBlocksGiveLightAndAtTheirVanillaLevel() {
        for (String name : EXPECTED) {
            Block block = block(name);
            if (GLOWING.contains(name)) {
                assertEquals(block.defaultBlockState().getLightEmission(), Throwables.lightLevel(block), name);
                assertEquals(15, Throwables.lightLevel(block), name);
            } else {
                assertEquals(0, Throwables.lightLevel(block), name);
            }
        }
        assertEquals(0, Throwables.lightLevel(Blocks.STONE));
    }

    @Test
    void slimeBouncesAndHoneySticks() {
        assertEquals(0.8, Throwables.bounce(Blocks.SLIME_BLOCK));
        // Only slime gives a full bounce; everything else is an ordinary hit.
        assertEquals(0.0, Throwables.bounce(Blocks.STONE));
        assertEquals(0.0, Throwables.bounce(Blocks.SAND));
        for (Block block : BuiltInRegistries.BLOCK) {
            assertEquals(block == Blocks.HONEY_BLOCK, Throwables.sticky(block), BuiltInRegistries.BLOCK.getKey(block).toString());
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
        assertEquals(Blocks.SAND.defaultBlockState(), Thrower.fallingState(Blocks.SAND));
    }

    @Test
    void anAddedBlockFliesLikeSand() {
        use(with("minecraft:stone"));
        Throwables.Kind stone = kind("stone");
        assertEquals(Throwables.Kind.plain(Throwables.Weight.LIGHT), stone);
        assertEquals(0.0, stone.damagePerBlock());
        assertEquals(0, stone.maxDamage());
        assertFalse(stone.shatters());
        assertEquals(0, Throwables.lightLevel(Blocks.STONE));
    }

    @Test
    void anAddedBlockThatEmitsLightGivesNoLightInFlight() {
        for (String name : List.of("lantern", "shroomlight", "jack_o_lantern")) {
            Block block = block(name);
            assertTrue(block.defaultBlockState().getLightEmission() > 0, name);
            use(with("minecraft:" + name));
            assertNotNull(Throwables.throwable(block), name);
            assertEquals(0, Throwables.lightLevel(block), name);
        }
    }

    @Test
    void removedDefaultsAreNoLongerThrowable() {
        use(without("minecraft:sand"));
        assertNull(Throwables.throwable(Blocks.SAND));
        assertNotNull(Throwables.throwable(Blocks.RED_SAND));

        use(without("minecraft:tnt"));
        assertNull(Throwables.throwable(Blocks.TNT));

        use(without("minecraft:glowstone"));
        assertNull(Throwables.throwable(Blocks.GLOWSTONE));
        assertEquals(0, Throwables.lightLevel(Blocks.GLOWSTONE));
        assertEquals(15, Throwables.lightLevel(Blocks.SEA_LANTERN));
    }

    @Test
    void defaultsKeepTheirKindsWhenOtherBlocksAreAdded() {
        use(with("minecraft:stone"));
        assertEquals(new Throwables.Kind(Throwables.Weight.HEAVY, 2.0, 40, false), kind("anvil"));
        assertEquals(new Throwables.Kind(Throwables.Weight.NORMAL, 6.0, 40, true), kind("pointed_dripstone"));
        assertEquals(Throwables.Kind.plain(Throwables.Weight.LIGHT), kind("slime_block"));
        assertEquals(Throwables.Kind.plain(Throwables.Weight.NORMAL), kind("tnt"));
        assertEquals(15, Throwables.lightLevel(Blocks.GLOWSTONE));
        assertEquals(0.8, Throwables.ownBounce(Blocks.SLIME_BLOCK));
    }

    @Test
    void surfaceRulesDontDependOnTheList() {
        use(new Config(false, List.of()));
        assertEquals(0.8, Throwables.bounce(Blocks.SLIME_BLOCK));
        assertEquals(0.8, Throwables.ownBounce(Blocks.SLIME_BLOCK));
        assertTrue(Throwables.sticky(Blocks.HONEY_BLOCK));
    }

    private static void use(Config config) {
        Config.use(config);
    }

    private static Config with(String id) {
        List<String> ids = new ArrayList<>(Config.defaults().throwableBlocks());
        ids.add(id);
        return new Config(false, ids);
    }

    private static Config without(String id) {
        List<String> ids = new ArrayList<>(Config.defaults().throwableBlocks());
        assertTrue(ids.remove(id), id);
        return new Config(false, ids);
    }

    private static Block block(String name) {
        Identifier id = Identifier.withDefaultNamespace(name);
        assertTrue(BuiltInRegistries.BLOCK.containsKey(id), name);
        return BuiltInRegistries.BLOCK.getValue(id);
    }

    private static Throwables.Kind kind(String name) {
        Throwables.Kind kind = Throwables.throwable(block(name));
        assertNotNull(kind, name);
        return kind;
    }
}
