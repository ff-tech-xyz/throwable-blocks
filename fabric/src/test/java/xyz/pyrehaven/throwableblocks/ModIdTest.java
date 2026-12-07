package xyz.pyrehaven.throwableblocks;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The mod ids in code (logger, NeoForge's @Mod) are the ones the build puts in the mod metadata. */
final class ModIdTest {
    @Test
    void theModIdsMatchTheBuild() throws IOException {
        Properties build = new Properties();
        try (Reader reader = Files.newBufferedReader(Path.of("gradle.properties"))) {
            build.load(reader);
        }
        assertEquals(build.getProperty("mod_id"), ThrowableBlocks.MOD_ID);
        assertEquals(build.getProperty("neoforge_mod_id"), ThrowableBlocks.NEOFORGE_MOD_ID);
    }
}
