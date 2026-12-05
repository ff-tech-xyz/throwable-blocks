package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigTest {
    @TempDir
    Path dir;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void firstStartWritesTheDefaultsAndReadsThemBack() throws IOException {
        Path file = dir.resolve("throwable-blocks.json");
        Config loaded = Config.load(file);
        assertEquals(Config.defaults(), loaded);
        assertSame(loaded, Config.current());
        assertEquals(loaded, parse(Files.readString(file, StandardCharsets.UTF_8)));
    }

    @Test
    void writtenFileIsOneShortLinePerBlock() {
        String json = Config.defaults().toJson();
        assertTrue(json.contains("\"minecraft:sand\": {}\n") || json.contains("\"minecraft:sand\": {},\n"), json);
        assertTrue(json.contains("\"minecraft:stone\": { \"weight\": 2.5 }"), "stone line");
        assertTrue(json.contains("\"minecraft:slime_block\": { \"bouncy\": 0.8 }"), "slime line");
        assertTrue(json.contains("\"minecraft:honey_block\": { \"sticky\": true }"), "honey line");
        for (String line : json.split("\n")) {
            assertTrue(line.length() < 140, "long line: " + line);
        }
    }

    @Test
    void leftOutSettingsUseDefaults() {
        Config config = parse("{ \"throwSpeed\": 2.0 }");
        assertEquals(2.0, config.throwSpeed());
        assertEquals(Config.defaults().blocks(), config.blocks());
        assertEquals(new Config.Tnt(true, 4.0), config.tnt());
    }

    @Test
    void emptyBlockEntryMeansDefault() {
        Config config = parse("{ \"blocks\": { \"minecraft:stone\": {} } }");
        assertEquals(Map.of("minecraft:stone", Config.BlockSettings.DEFAULT), config.blocks());
        Config.BlockSettings blank = Config.BlockSettings.DEFAULT;
        assertEquals(1.0, blank.weight());
        assertEquals(0.15, blank.bouncy());
        assertFalse(blank.sticky());
        assertTrue(blank.throwable());
        assertFalse(blank.heavy());
    }

    @Test
    void everyBlockSettingCanBeSet() {
        Config config = parse("""
                { "blocks": { "minecraft:stone": {
                    "weight": 2, "bouncy": 0.4, "sticky": true, "slide": 0.5, "damagePerBlock": 1.5,
                    "maxDamage": 20, "shatters": true, "throwable": false } } }
                """);
        assertEquals(new Config.BlockSettings(2, 0.4, true, 0.5, 1.5, 20, true, false),
                config.blocks().get("minecraft:stone"));
        assertEquals(config, parse(config.toJson()));
    }

    @Test
    void heavyStartsAtWeightTwo() {
        assertFalse(Config.BlockSettings.DEFAULT.withWeight(1.9).heavy());
        assertTrue(Config.BlockSettings.DEFAULT.withWeight(2.0).heavy());
    }

    @Test
    void heavierBlocksAreThrownSlower() {
        Config config = Config.defaults();
        assertEquals(1.2, config.launchSpeed(Config.BlockSettings.DEFAULT), 1e-9);
        assertEquals(0.6, config.launchSpeed(Config.BlockSettings.DEFAULT.withWeight(2.0)), 1e-9);
    }

    @Test
    void secondsBecomeTicks() {
        Config config = parse("{ \"cooldownSeconds\": 0.5, \"tnt\": { \"fuseSeconds\": 4 } }");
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
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"bouncy\": 1.0 } } }", "bouncy");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"slide\": 0 } } }", "slide");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"sticky\": 1 } } }", "sticky");
        assertProblem("{ \"blocks\": { \"minecraft:anvil\": { \"maxDamage\": 2.5 } } }", "maxDamage");
        // Settings from earlier test builds are named so they can be fixed.
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"slimeBounce\": 0.8 } } }", "slimeBounce");
        assertProblem("{ \"blocks\": { \"minecraft:sand\": { \"damage\": 2 } } }", "damage");
        assertProblem("{ \"consumeItem\": \"yes\" }", "consumeItem");
        assertProblem("{ \"throwspeed\": 1 }", "throwspeed");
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

    private static Config parse(String json) {
        return Config.parse(json, Config::defaults);
    }

    private static void assertProblem(String json, String mentioned) {
        IllegalArgumentException problem = assertThrows(IllegalArgumentException.class, () -> parse(json));
        assertTrue(problem.getMessage().contains(mentioned), problem.getMessage());
    }
}
