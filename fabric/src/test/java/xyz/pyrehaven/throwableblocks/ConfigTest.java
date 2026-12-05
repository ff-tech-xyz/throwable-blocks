package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigTest {
    @TempDir
    Path dir;

    @Test
    void firstStartWritesTheDefaults() throws IOException {
        Path file = dir.resolve("throwable-blocks.json");
        Config loaded = Config.load(file);
        assertEquals(Config.defaults(), loaded);
        assertSame(loaded, Config.current());
        assertEquals(Config.defaults(), Config.parse(Files.readString(file, StandardCharsets.UTF_8)));
    }

    @Test
    void documentedExampleIsTheDefaults() throws IOException {
        String example = Files.readString(Path.of("docs", "throwable-blocks-config.json"), StandardCharsets.UTF_8);
        assertEquals(Config.defaults(), Config.parse(example));
    }

    @Test
    void leftOutSettingsUseDefaults() {
        Config config = Config.parse("{ \"throwSpeed\": 2.0 }");
        assertEquals(2.0, config.throwSpeed());
        assertEquals(Config.defaults().blocks(), config.blocks());
        assertEquals(Config.defaults().tnt(), config.tnt());
    }

    @Test
    void blocksListReplacesTheDefaultList() {
        Config config = Config.parse("{ \"blocks\": { \"minecraft:stone\": { \"weight\": 2 } } }");
        assertEquals(1, config.blocks().size());
        Config.BlockSettings stone = config.blocks().get("minecraft:stone");
        assertEquals(2.0, stone.weight());
        assertEquals(Config.BlockSettings.DEFAULT.withWeight(2.0), stone);
    }

    @Test
    void damageDefaultsAreVanillas() {
        Map<String, Config.BlockSettings> blocks = Config.defaults().blocks();
        for (String anvil : List.of("minecraft:anvil", "minecraft:chipped_anvil", "minecraft:damaged_anvil")) {
            assertEquals(2.0, blocks.get(anvil).damagePerBlock(), anvil); // AnvilBlock
            assertEquals(40, blocks.get(anvil).maxDamage(), anvil);
        }
        for (String spike : List.of("minecraft:pointed_dripstone", "minecraft:sulfur_spike")) {
            assertEquals(6.0, blocks.get(spike).damagePerBlock(), spike); // one-block stalactite
            assertEquals(40, blocks.get(spike).maxDamage(), spike);
        }
        blocks.forEach((id, settings) -> {
            if (!id.contains("anvil") && !id.equals("minecraft:pointed_dripstone") && !id.equals("minecraft:sulfur_spike")) {
                assertEquals(0.0, settings.damagePerBlock(), id + " doesn't hurt in vanilla");
            }
        });
    }

    @Test
    void everyBlockSettingCanBeSet() {
        Config config = Config.parse("""
                { "blocks": { "minecraft:stone": {
                    "weight": 2, "damagePerBlock": 1.5, "maxDamage": 20, "slide": 0.5,
                    "bounce": 0.4, "slimeBounce": 0.9, "sticksToHoney": false, "shatters": true } } }
                """);
        assertEquals(new Config.BlockSettings(2, 1.5, 20, 0.5, 0.4, 0.9, false, true),
                config.blocks().get("minecraft:stone"));
        assertEquals(config, Config.parse(config.toJson()));
    }

    @Test
    void movementDefaultsAreTheAgreedOnes() {
        Map<String, Config.BlockSettings> blocks = Config.defaults().blocks();
        Config.BlockSettings sand = blocks.get("minecraft:sand");
        assertEquals(0.15, sand.bounce());
        assertEquals(0.8, sand.slimeBounce());
        assertTrue(sand.sticksToHoney());
        assertFalse(sand.shatters());
        for (String spike : List.of("minecraft:pointed_dripstone", "minecraft:sulfur_spike")) {
            assertTrue(blocks.get(spike).shatters(), spike);
            assertFalse(blocks.get(spike).sticksToHoney(), spike);
        }
    }

    @Test
    void heavierBlocksAreThrownSlower() {
        Config config = Config.defaults();
        assertEquals(1.2, config.launchSpeed(Config.BlockSettings.DEFAULT), 1e-9);
        assertEquals(0.6, config.launchSpeed(Config.BlockSettings.DEFAULT.withWeight(2.0)), 1e-9);
    }

    @Test
    void secondsBecomeTicks() {
        Config config = Config.parse("{ \"cooldownSeconds\": 0.5, \"tnt\": { \"fuseSeconds\": 4 } }");
        assertEquals(10, config.cooldownTicks());
        assertEquals(80, config.fuseTicks());
        assertTrue(config.tnt().explodeOnImpact());
    }

    @Test
    void badValuesAreRejectedWithTheirName() {
        assertProblem("{ \"throwSpeed\": 0 }", "throwSpeed");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"weight\": -1 } } }", "minecraft:sand");
        assertProblem("{ \"blocks\": { \"Sand\": {} } }", "Sand");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"wieght\": 1 } } }", "wieght");
        assertProblem("{ \"consumeItem\": \"yes\" }", "consumeItem");
        assertProblem("{ \"throwspeed\": 1 }", "throwspeed");
        assertProblem("{ \"blocks\": { \"minecraft:anvil\": { \"maxDamage\": 2.5 } } }", "maxDamage");
        assertProblem("{ \"blocks\": { \"minecraft:anvil\": { \"damage\": 2 } } }", "damage");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"bounce\": 1.0 } } }", "bounce");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"slide\": 0 } } }", "slide");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"shatters\": 1 } } }", "shatters");
        assertProblem("not json", "JSON");
    }

    @Test
    void failedReloadKeepsTheOldSettings() throws IOException {
        Path file = dir.resolve("throwable-blocks.json");
        Config before = Config.load(file);
        Files.writeString(file, "{ \"throwSpeed\": -5 }", StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> Config.reload(file));
        assertSame(before, Config.current());
    }

    private static void assertProblem(String json, String mentioned) {
        IllegalArgumentException problem = assertThrows(IllegalArgumentException.class, () -> Config.parse(json));
        assertTrue(problem.getMessage().contains(mentioned), problem.getMessage());
        assertFalse(problem.getMessage().isBlank());
    }
}
