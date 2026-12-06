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
import java.util.Map;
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
            "pointed_dripstone", "slime_block", "honey_block", "end_rod", "ochre_froglight",
            "verdant_froglight", "pearlescent_froglight");
    private static final List<String> FROGLIGHTS = List.of("ochre_froglight", "verdant_froglight",
            "pearlescent_froglight");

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
        for (String name : List.of("stone", "dirt", "scaffolding", "sulfur_spike", "oak_door",
                "glass", "white_wool", "light", "water", "glowstone", "sea_lantern")) {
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
    void weightsOfTheDefaults() {
        for (String name : List.of("anvil", "chipped_anvil", "damaged_anvil")) {
            assertEquals(Throwables.Weight.HEAVY, kind(name).weight(), name);
        }
        assertEquals(1.5, kind("gravel").weight().value(), 1e-9);
        // Pointed dripstone is 1.5 hard, like stone.
        assertEquals(1.5 + 0.9 / 4.4 * 1.5, kind("pointed_dripstone").weight().value(), 1e-6);
        // Suspicious gravel is only 0.25 hard (gravel is 0.6), so it is now as light as sand.
        for (String name : List.of("sand", "red_sand", "suspicious_sand", "suspicious_gravel", "white_concrete_powder", "slime_block",
                "honey_block", "tnt", "end_rod", "ochre_froglight", "verdant_froglight", "pearlescent_froglight")) {
            assertEquals(1.0, kind(name).weight().value(), 1e-9, name);
        }
        // The dragon egg (hardness 3) now flies by its hardness: between gravel and an anvil.
        assertEquals(1.5 + 2.4 / 4.4 * 1.5, kind("dragon_egg").weight().value(), 1e-6);
        assertEquals(1.2, Throwables.Weight.LIGHT.speed(), 1e-9);
        assertEquals(0.8, Throwables.Weight.NORMAL.speed(), 1e-9);
        assertEquals(0.4, Throwables.Weight.HEAVY.speed(), 1e-9);
        assertEquals(1.2, kind("sand").weight().speed(), 1e-9);
        assertEquals(0.8, kind("gravel").weight().speed(), 1e-9);
        assertEquals(0.4, kind("anvil").weight().speed(), 1e-9);
    }

    @Test
    void weightFromHardness() {
        assertEquals(3.0, weight(-1.0F), 1e-12);
        assertEquals(1.0, weight(0.0F), 1e-12);
        assertEquals(1.0, weight(0.3F), 1e-12);
        assertEquals(1.0, weight(0.5F), 1e-12);
        assertEquals(1.25, weight(0.55F), 1e-6);
        assertEquals(1.5, weight(0.6F), 1e-12);
        assertEquals(1.5 + 0.9 / 4.4 * 1.5, weight(1.5F), 1e-6);
        assertEquals(1.5 + 2.4 / 4.4 * 1.5, weight(3.0F), 1e-6);
        assertEquals(3.0, weight(5.0F), 1e-12);
        assertEquals(3.0, weight(50.0F), 1e-12);
        assertTrue(Throwables.Weight.fromHardness(-1.0F).heavy(), "unbreakable");
        assertTrue(Throwables.Weight.fromHardness(5.0F).heavy());
        assertTrue(Throwables.Weight.fromHardness(50.0F).heavy());
        for (float hardness : new float[] {0.0F, 0.5F, 0.6F, 1.5F, 3.0F, 4.99F}) {
            assertFalse(Throwables.Weight.fromHardness(hardness).heavy(), "hardness " + hardness);
        }
        double previous = 0.0;
        for (int i = 0; i <= 1200; i++) {
            float hardness = i * 0.01F;
            double value = weight(hardness);
            assertTrue(value >= previous, "never lighter when harder, at " + hardness);
            assertTrue(value >= 1.0 && value <= 3.0, "in range at " + hardness);
            previous = value;
        }
    }

    @Test
    void damageGrowsWithWeightPastGravel() {
        assertEquals(0.0, Throwables.Kind.damagePerBlock(Throwables.Weight.LIGHT));
        assertEquals(0.0, Throwables.Kind.damagePerBlock(Throwables.Weight.NORMAL));
        assertEquals(1.0, Throwables.Kind.damagePerBlock(new Throwables.Weight(2.25)), 1e-12);
        assertEquals(2.0, Throwables.Kind.damagePerBlock(Throwables.Weight.HEAVY), 1e-12);
        assertEquals(plain(Throwables.Weight.LIGHT), Throwables.Kind.of(Throwables.Weight.LIGHT, false));
        assertEquals(plain(Throwables.Weight.NORMAL), Throwables.Kind.of(Throwables.Weight.NORMAL, false));
        assertEquals(new Throwables.Kind(Throwables.Weight.HEAVY, 2.0, 40, false),
                Throwables.Kind.of(Throwables.Weight.HEAVY, false));
        Throwables.Kind between = Throwables.Kind.of(new Throwables.Weight(2.25), false);
        assertEquals(1.0, between.damagePerBlock(), 1e-12);
        assertEquals(40, between.maxDamage());
        assertFalse(between.shatters());
    }

    @Test
    void addedBlocksGetTheirWeightFromHardness() {
        Map<Block, Throwables.Kind> built = Throwables.build(List.of("minecraft:obsidian", "minecraft:stone",
                "minecraft:dirt", "minecraft:bedrock", "minecraft:glass"));
        assertEquals(Throwables.Kind.of(Throwables.Weight.HEAVY, false), built.get(Blocks.OBSIDIAN));
        assertEquals(Throwables.Kind.of(Throwables.Weight.HEAVY, false), built.get(Blocks.BEDROCK));
        assertEquals(plain(Throwables.Weight.LIGHT), built.get(Blocks.DIRT));
        Throwables.Kind stone = built.get(Blocks.STONE);
        assertEquals(1.5 + 0.9 / 4.4 * 1.5, stone.weight().value(), 1e-6);
        assertTrue(stone.damagePerBlock() > 0.0 && stone.damagePerBlock() < 2.0, "stone " + stone);
        assertEquals(40, stone.maxDamage());
        assertEquals(plain(Throwables.Weight.LIGHT), built.get(Blocks.GLASS), "glass is 0.3");
    }

    @Test
    void everyDefaultFliesByItsHardnessAlone() {
        Map<String, Throwables.Kind> kinds = Throwables.defaultKinds();
        assertEquals(EXPECTED, List.copyOf(kinds.keySet()));
        assertEquals(EXPECTED, Throwables.defaultIds());
        for (String name : EXPECTED) {
            assertEquals(byHardness(name), kinds.get(name), name);
            assertEquals(byHardness(name), kind(name), name);
        }
    }

    @Test
    void theFormerSpecialsGetExactlyTheHardnessNumbers() {
        // Anvils: hardness 5, as heavy as it gets, the anvil's 2 per block up to 40, slowest throw.
        for (String name : List.of("anvil", "chipped_anvil", "damaged_anvil")) {
            assertEquals(new Throwables.Kind(Throwables.Weight.HEAVY, 2.0, 40, false), kind(name), name);
            assertTrue(kind(name).weight().heavy(), name);
            assertEquals(0.4, kind(name).weight().speed(), 1e-9, name);
        }
        // Light and harmless: sand, slime, honey, TNT and the end rod (all hardness 0 to 0.5).
        for (String name : List.of("sand", "slime_block", "honey_block", "tnt", "end_rod")) {
            assertEquals(plain(Throwables.Weight.LIGHT), kind(name), name);
            assertEquals(1.2, kind(name).weight().speed(), 1e-9, name);
        }
        // Gravel (0.6): the last weight that does no damage.
        assertEquals(plain(Throwables.Weight.NORMAL), kind("gravel"));
        assertEquals(0.8, kind("gravel").weight().speed(), 1e-9);
        // Pointed dripstone (1.5): a little heavier than gravel, a little damage, and it shatters.
        Throwables.Kind dripstone = kind("pointed_dripstone");
        double weight = 1.5 + 0.9 / 4.4 * 1.5;
        assertEquals(weight, dripstone.weight().value(), 1e-6);
        assertEquals(2.0 * (weight - 1.5) / 1.5, dripstone.damagePerBlock(), 1e-6);
        assertEquals(0.409, dripstone.damagePerBlock(), 1e-3);
        assertEquals(40, dripstone.maxDamage());
        assertTrue(dripstone.shatters());
        assertFalse(dripstone.weight().heavy());
        assertEquals(14, Throwables.lightLevel(Thrower.fallingState(Blocks.END_ROD)));
    }

    @Test
    void onlyPointedDripstoneShatters() {
        for (Block block : BuiltInRegistries.BLOCK) {
            assertEquals(block == Blocks.POINTED_DRIPSTONE, Throwables.Kind.of(block).shatters(),
                    BuiltInRegistries.BLOCK.getKey(block).toString());
        }
        use(with("minecraft:stone"));
        for (Block block : BuiltInRegistries.BLOCK) {
            Throwables.Kind kind = Throwables.throwable(block);
            if (kind != null) {
                assertEquals(block == Blocks.POINTED_DRIPSTONE, kind.shatters(),
                        BuiltInRegistries.BLOCK.getKey(block).toString());
            }
        }
    }

    @Test
    void slimeStillFullyBouncesButNothingHeavyDoes() {
        Throwables.Kind slime = kind("slime_block");
        assertFalse(slime.weight().heavy());
        double own = Throwables.ownBounce(Blocks.SLIME_BLOCK);
        assertEquals(0.8, own);
        assertEquals(0.8, Settle.bounceShare(slime.weight().heavy(), 0.0, own));
        assertEquals(0.8, Settle.bounceShare(kind("sand").weight().heavy(), Throwables.bounce(Blocks.SLIME_BLOCK), 0.0));
        Throwables.Kind anvil = kind("anvil");
        assertTrue(anvil.weight().heavy());
        assertEquals(0.0, Settle.bounceShare(anvil.weight().heavy(), Throwables.bounce(Blocks.SLIME_BLOCK), 0.0));
        // Slime as heavy as an anvil (hardness 5 or more) would never full-bounce either.
        assertEquals(0.0, Settle.bounceShare(Throwables.Weight.fromHardness(5.0F).heavy(), 0.0, own));
    }

    @Test
    void theDefaultsGiveTheirOwnVanillaLight() {
        for (String name : EXPECTED) {
            BlockState flying = Thrower.fallingState(block(name));
            assertEquals(flying.getLightEmission(), Throwables.lightLevel(flying), name);
            if (FROGLIGHTS.contains(name)) {
                assertEquals(15, Throwables.lightLevel(flying), name);
            } else if (name.equals("end_rod")) {
                assertEquals(14, Throwables.lightLevel(flying), name);
            } else if (name.equals("dragon_egg")) {
                // The dragon egg gives off light 1 as a placed block, so it now glows faintly in flight too.
                assertEquals(1, Throwables.lightLevel(flying), name);
            } else {
                assertEquals(0, Throwables.lightLevel(flying), name);
            }
        }
        assertEquals(0, Throwables.lightLevel(Blocks.STONE.defaultBlockState()));
    }

    @Test
    void lightComesFromTheStateBelowFifteenToo() {
        assertEquals(15, Throwables.lightLevel(Blocks.GLOWSTONE.defaultBlockState()));
        assertEquals(15, Throwables.lightLevel(Blocks.SEA_LANTERN.defaultBlockState()));
        assertEquals(15, Throwables.lightLevel(Blocks.OCHRE_FROGLIGHT.defaultBlockState()));
        assertEquals(14, Throwables.lightLevel(Blocks.END_ROD.defaultBlockState()));
        assertEquals(3, Throwables.lightLevel(Blocks.MAGMA_BLOCK.defaultBlockState()));
        assertEquals(0, Throwables.lightLevel(Blocks.SAND.defaultBlockState()));
        assertEquals(0, Throwables.lightLevel(Blocks.OBSIDIAN.defaultBlockState()));
        BlockState lamp = Blocks.REDSTONE_LAMP.defaultBlockState();
        assertEquals(15, Throwables.lightLevel(lamp.setValue(BlockStateProperties.LIT, true)));
        assertEquals(0, Throwables.lightLevel(lamp.setValue(BlockStateProperties.LIT, false)));
        int[] candleLevels = {3, 6, 9, 12};
        for (int candles = 1; candles <= 4; candles++) {
            BlockState lit = Blocks.CANDLE.defaultBlockState()
                    .setValue(BlockStateProperties.CANDLES, candles).setValue(BlockStateProperties.LIT, true);
            assertEquals(candleLevels[candles - 1], Throwables.lightLevel(lit), candles + " lit candles");
            assertEquals(lit.getLightEmission(), Throwables.lightLevel(lit));
            assertEquals(0, Throwables.lightLevel(lit.setValue(BlockStateProperties.LIT, false)), candles + " unlit");
        }
        for (int pickles = 1; pickles <= 4; pickles++) {
            BlockState wet = Blocks.SEA_PICKLE.defaultBlockState()
                    .setValue(BlockStateProperties.PICKLES, pickles).setValue(BlockStateProperties.WATERLOGGED, true);
            int level = Throwables.lightLevel(wet);
            assertEquals(wet.getLightEmission(), level, pickles + " pickles");
            assertTrue(level > 0 && level <= 15, pickles + " pickles: " + level);
        }
        // Whatever a block's state says, the light block level stays 0..15.
        for (Block block : BuiltInRegistries.BLOCK) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                int level = Throwables.lightLevel(state);
                assertTrue(level >= 0 && level <= 15, state.toString());
            }
        }
    }

    @Test
    void addedBlocksThatEmitLightGlowInFlight() {
        for (String name : List.of("lantern", "shroomlight", "jack_o_lantern")) {
            Block block = block(name);
            use(with("minecraft:" + name));
            assertNotNull(Throwables.throwable(block), name);
            BlockState flying = Thrower.fallingState(block);
            assertTrue(Throwables.lightLevel(flying) > 0, name);
            assertEquals(flying.getLightEmission(), Throwables.lightLevel(flying), name);
        }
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
    void honeyIsALightHarmlessStickyThrow() {
        Throwables.Kind honey = kind("honey_block");
        assertEquals(byHardness("honey_block"), honey);
        assertEquals(plain(Throwables.Weight.LIGHT), honey);
        assertFalse(honey.weight().heavy());
        assertEquals(0.0, honey.damagePerBlock());
        assertEquals(0, honey.maxDamage());
        assertFalse(honey.shatters());
        assertEquals(plain(Throwables.Weight.LIGHT), Throwables.defaultKinds().get("honey_block"));
        assertTrue(Throwables.sticky(Blocks.HONEY_BLOCK));
        assertFalse(Throwables.sticky(Blocks.SLIME_BLOCK));
        assertEquals(0.0, Throwables.bounce(Blocks.HONEY_BLOCK));
        assertEquals(0.0, Throwables.ownBounce(Blocks.HONEY_BLOCK));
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
    void anAddedBlockFliesByItsHardness() {
        use(with("minecraft:stone"));
        Throwables.Kind stone = kind("stone");
        assertEquals(Throwables.Kind.of(Throwables.Weight.fromHardness(1.5F), false), stone);
        assertFalse(stone.shatters());
        use(with("minecraft:dirt"));
        assertEquals(plain(Throwables.Weight.LIGHT), kind("dirt"));
        assertEquals(0, Throwables.lightLevel(Blocks.STONE.defaultBlockState()));
    }

    @Test
    void removedDefaultsAreNoLongerThrowable() {
        use(without("minecraft:sand"));
        assertNull(Throwables.throwable(Blocks.SAND));
        assertNotNull(Throwables.throwable(Blocks.RED_SAND));

        use(without("minecraft:tnt"));
        assertNull(Throwables.throwable(Blocks.TNT));

        use(without("minecraft:end_rod"));
        assertNull(Throwables.throwable(Blocks.END_ROD));
        assertNotNull(Throwables.throwable(Blocks.OCHRE_FROGLIGHT));
    }

    @Test
    void defaultsKeepTheirKindsWhenOtherBlocksAreAdded() {
        use(with("minecraft:stone"));
        for (String name : List.of("anvil", "pointed_dripstone", "slime_block", "honey_block", "tnt", "end_rod")) {
            assertEquals(byHardness(name), kind(name), name);
        }
        assertEquals(15, Throwables.lightLevel(Blocks.GLOWSTONE.defaultBlockState()));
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

    private static double weight(float hardness) {
        return Throwables.Weight.fromHardness(hardness).value();
    }

    private static Throwables.Kind plain(Throwables.Weight weight) {
        return new Throwables.Kind(weight, 0.0, 0, false);
    }

    /**
     * What the hardness mapping gives this vanilla block, worked out here from its registry hardness:
     * weight from hardness, no damage up to 1.5, then evenly up to 2 per block at 3.0, capped at 40.
     */
    private static Throwables.Kind byHardness(String name) {
        Block block = block(name);
        Throwables.Weight weight = Throwables.Weight.fromHardness(block.defaultDestroyTime());
        double damage = weight.value() <= 1.5 ? 0.0 : 2.0 * Math.min(1.0, (weight.value() - 1.5) / 1.5);
        return new Throwables.Kind(weight, damage, damage > 0.0 ? 40 : 0, name.equals("pointed_dripstone"));
    }

    private static Throwables.Kind kind(String name) {
        Throwables.Kind kind = Throwables.throwable(block(name));
        assertNotNull(kind, name);
        return kind;
    }
}
