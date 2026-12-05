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
        assertEquals(Config.DEFAULT_DAMAGE_PER_BLOCK, stone.damagePerBlock());
        assertEquals(Config.DEFAULT_MAX_DAMAGE, stone.maxDamage());
    }

    @Test
    void damageDefaultsAreVanillas() {
        Map<String, Config.BlockSettings> blocks = Config.defaults().blocks();
        for (String anvil : List.of("minecraft:anvil", "minecraft:chipped_anvil", "minecraft:damaged_anvil")) {
            assertEquals(new Config.BlockSettings(3.0, 2.0, 40), blocks.get(anvil), anvil); // AnvilBlock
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
    void heavierBlocksAreThrownSlower() {
        Config config = Config.defaults();
        assertEquals(1.2, config.launchSpeed(new Config.BlockSettings(1.0, 0, 40)), 1e-9);
        assertEquals(0.6, config.launchSpeed(new Config.BlockSettings(2.0, 0, 40)), 1e-9);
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
