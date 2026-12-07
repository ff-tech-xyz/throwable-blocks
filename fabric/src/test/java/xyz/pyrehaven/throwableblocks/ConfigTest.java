package xyz.pyrehaven.throwableblocks;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigTest {
    private static final List<String> EXPECTED = List.of("sand", "red_sand", "gravel", "suspicious_sand",
            "suspicious_gravel", "white_concrete_powder", "orange_concrete_powder", "magenta_concrete_powder",
            "light_blue_concrete_powder", "yellow_concrete_powder", "lime_concrete_powder", "pink_concrete_powder",
            "gray_concrete_powder", "light_gray_concrete_powder", "cyan_concrete_powder", "purple_concrete_powder",
            "blue_concrete_powder", "brown_concrete_powder", "green_concrete_powder", "red_concrete_powder",
            "black_concrete_powder", "anvil", "chipped_anvil", "damaged_anvil", "dragon_egg", "tnt",
            "pointed_dripstone", "sulfur_spike", "slime_block", "honey_block", "end_rod", "ochre_froglight",
            "verdant_froglight", "pearlescent_froglight");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void resetToDefaults() {
        Config.use(Config.defaults());
    }

    @Test
    void defaultsAreTheThirtyFourBlocksAndRoundTrip() {
        Config defaults = Config.defaults();
        assertFalse(defaults.sneakToThrow());
        assertEquals(EXPECTED.stream().map(id -> "minecraft:" + id).toList(), defaults.throwableBlocks());
        assertEquals(34, defaults.throwableBlocks().size());
        assertTrue(defaults.throwableBlocks().contains("minecraft:end_rod"));
        assertFalse(defaults.throwableBlocks().contains("minecraft:glowstone"));
        assertFalse(defaults.throwableBlocks().contains("minecraft:sea_lantern"));
        assertTrue(defaults.throwableBlocks().contains("minecraft:honey_block"));
        assertEquals(defaults, Config.parse(defaults.toJson()));
        String json = defaults.toJson();
        assertTrue(json.contains("\"sneakToThrow\": false"), json);
        assertTrue(json.contains("\n    \"minecraft:sand\",\n    \"minecraft:red_sand\",\n"), json);
    }

    @Test
    void missingKeysTakeTheirDefaults() {
        assertEquals(Config.defaults(), Config.parse("{}"));
        assertEquals(new Config(true, Config.defaults().throwableBlocks()), Config.parse("{\"sneakToThrow\": true}"));
        assertEquals(new Config(false, List.of("minecraft:sand")),
                Config.parse("{\"throwableBlocks\": [\"minecraft:sand\"]}"));
    }

    @Test
    void sneakToThrowIsRead() {
        assertTrue(Config.parse("{\"sneakToThrow\": true, \"throwableBlocks\": []}").sneakToThrow());
        assertFalse(Config.parse("{\"sneakToThrow\": false, \"throwableBlocks\": []}").sneakToThrow());
    }

    @Test
    void removingAnEntryMakesThatBlockUnthrowable() {
        List<String> ids = new ArrayList<>(Config.defaults().throwableBlocks());
        ids.remove("minecraft:sand");
        Config config = Config.parse(new Config(false, ids).toJson());
        assertEquals(33, config.throwableBlocks().size());
        Config.use(config);
        assertNull(Throwables.throwable(Blocks.SAND));
        assertNotNull(Throwables.throwable(Blocks.RED_SAND));
    }

    @Test
    void anEmptyListMeansNothingIsThrowable() {
        Config config = Config.parse("{\"throwableBlocks\": []}");
        assertEquals(List.of(), config.throwableBlocks());
        Config.use(config);
        assertNull(Throwables.throwable(Blocks.SAND));
        assertNull(Throwables.throwable(Blocks.ANVIL));
        assertNull(Throwables.throwable(Blocks.END_ROD));
    }

    @Test
    void invalidJsonOrWrongTypesFail() {
        for (String json : List.of("", "not json", "{", "[]", "\"text\"", "{\"sneakToThrow\": \"yes\"}",
                "{\"sneakToThrow\": 1}", "{\"sneakToThrow\": null}", "{\"throwableBlocks\": \"minecraft:sand\"}",
                "{\"throwableBlocks\": [1]}", "{\"throwableBlocks\": [[\"minecraft:sand\"]]}",
                "{\"throwableBlocks\": [null]}")) {
            assertThrows(IllegalArgumentException.class, () -> Config.parse(json), json);
        }
    }

    @Test
    void loadWritesTheDefaultsWhenTheFileIsMissing(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config").resolve(Config.FILE);
        assertEquals(Config.defaults(), Config.load(file));
        assertTrue(Files.exists(file));
        String written = Files.readString(file, StandardCharsets.UTF_8);
        assertEquals(Config.defaults().toJson(), written);
        assertTrue(written.contains("\"minecraft:slime_block\",\n    \"minecraft:honey_block\",\n"), written);
        assertEquals(34, Config.load(file).throwableBlocks().size());
        assertEquals(Config.defaults(), Config.load(file));
    }

    @Test
    void loadReadsTheFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(Config.FILE);
        Files.writeString(file, "{\"sneakToThrow\": true, \"throwableBlocks\": [\"minecraft:stone\"]}");
        assertEquals(new Config(true, List.of("minecraft:stone")), Config.load(file));
    }

    @Test
    void aBrokenFileFallsBackToTheDefaultsAndIsLeftAlone(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(Config.FILE);
        for (String broken : List.of("{\"sneakToThrow\": tru", "{\"throwableBlocks\": [3]}")) {
            Files.writeString(file, broken);
            assertEquals(Config.defaults(), Config.load(file));
            assertEquals(broken, Files.readString(file));
        }
    }

    @Test
    void unknownIdsAreSkippedAndTheRestStillWork() {
        Config.use(Config.parse("{\"throwableBlocks\": [\"minecraft:no_such_block\", \"not a valid id!\","
                + " \"othermod:thing\", \"minecraft:sand\", \"minecraft:sand\", \"minecraft:anvil\"]}"));
        assertNotNull(Throwables.throwable(Blocks.SAND));
        assertEquals(Throwables.Weight.HEAVY, Throwables.throwable(Blocks.ANVIL).weight());
        assertNull(Throwables.throwable(Blocks.GRAVEL));
    }

    // --- TNT options ---

    @Test
    void tntOptionsDefaultToNoFuseAndImpact() {
        Config defaults = Config.defaults();
        assertTrue(defaults.disableTntFuse());
        assertTrue(defaults.tntExplodeOnImpact());
        Config parsed = Config.parse("{}");
        assertTrue(parsed.disableTntFuse(), "missing key takes the default");
        assertTrue(parsed.tntExplodeOnImpact(), "missing key takes the default");
        assertTrue(Config.parse("{\"tntExplodeOnImpact\": false}").disableTntFuse());
        assertTrue(Config.parse("{\"disableTntFuse\": false}").tntExplodeOnImpact());
    }

    @Test
    void allFourTntCombinationsAreRead() {
        for (boolean noFuse : new boolean[] {true, false}) {
            for (boolean impact : new boolean[] {true, false}) {
                Config config = Config.parse("{\"disableTntFuse\": " + noFuse + ", \"tntExplodeOnImpact\": " + impact
                        + ", \"sneakToThrow\": true, \"throwableBlocks\": [\"minecraft:tnt\"]}");
                assertEquals(new Config(true, List.of("minecraft:tnt"), noFuse, impact, true), config);
                assertEquals(config, Config.parse(config.toJson()), "round trip " + noFuse + "/" + impact);
            }
        }
    }

    @Test
    void wrongTntTypesFallBackToTheDefaults(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(Config.FILE);
        for (String json : List.of("{\"disableTntFuse\": \"no\"}", "{\"disableTntFuse\": 0}",
                "{\"tntExplodeOnImpact\": null}", "{\"tntExplodeOnImpact\": [true]}",
                "{\"disableTntFuse\": false, \"tntExplodeOnImpact\": \"false\"}")) {
            assertThrows(IllegalArgumentException.class, () -> Config.parse(json), json);
            Files.writeString(file, json);
            Config loaded = Config.load(file);
            assertTrue(loaded.disableTntFuse(), json);
            assertTrue(loaded.tntExplodeOnImpact(), json);
            assertEquals(json, Files.readString(file), "left alone");
        }
    }

    @Test
    void toJsonAndAFreshFileHoldBothTntKeys(@TempDir Path dir) throws IOException {
        String json = new Config(false, List.of(), false, true, true).toJson();
        assertTrue(json.contains("\"disableTntFuse\": false"), json);
        assertTrue(json.contains("\"tntExplodeOnImpact\": true"), json);
        Path file = dir.resolve(Config.FILE);
        Config.load(file);
        String fresh = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(fresh.contains("\"disableTntFuse\": true"), fresh);
        assertTrue(fresh.contains("\"tntExplodeOnImpact\": true"), fresh);
    }

    @Test
    void unknownKeysAreListedOnceAndIgnored() {
        assertEquals(List.of("sneakToThrw", "oldOption"), Config.unknownKeys(JsonParser.parseString(
                "{\"sneakToThrw\": true, \"movingLight\": false, \"oldOption\": 3, \"throwableBlocks\": []}")
                .getAsJsonObject()));
        assertEquals(List.of(), Config.unknownKeys(JsonParser.parseString(Config.defaults().toJson()).getAsJsonObject()));
        // The rest is still read; the typo doesn't count as sneakToThrow.
        Config config = Config.parse("{\"sneakToThrw\": true, \"movingLight\": false}");
        assertFalse(config.sneakToThrow());
        assertFalse(config.movingLight());
    }

    // --- moving light ---

    @Test
    void movingLightDefaultsToOnAndIsRead() {
        assertTrue(Config.defaults().movingLight());
        assertTrue(Config.parse("{}").movingLight(), "missing key takes the default");
        assertFalse(Config.parse("{\"movingLight\": false}").movingLight());
        assertTrue(Config.parse("{\"movingLight\": true}").movingLight());
        Config off = new Config(false, List.of("minecraft:end_rod"), true, true, false);
        String json = off.toJson();
        assertTrue(json.contains("\"movingLight\": false"), json);
        assertEquals(off, Config.parse(json), "round trip");
        assertTrue(Config.defaults().toJson().contains("\"movingLight\": true"));
    }

    @Test
    void aWrongMovingLightTypeFallsBackToTheDefaults(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(Config.FILE);
        for (String json : List.of("{\"movingLight\": \"off\"}", "{\"movingLight\": 0}", "{\"movingLight\": null}")) {
            assertThrows(IllegalArgumentException.class, () -> Config.parse(json), json);
            Files.writeString(file, json);
            assertTrue(Config.load(file).movingLight(), json);
            assertEquals(json, Files.readString(file), "left alone");
        }
    }

    @Test
    void currentIsTheConfigInUse() {
        Config config = new Config(true, List.of("minecraft:sand"));
        Config.use(config);
        assertEquals(config, Config.current());
    }
}
