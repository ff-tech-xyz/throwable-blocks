package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Turns the config's block ids into real blocks. The one place that answers "can this block be
 * thrown, and how?" and "how does this block act when something thrown hits it?". Rebuilt when the
 * server starts and after a reload, once every block (modded ones too) is registered.
 */
public final class ThrowableList {
    private static final Logger LOGGER = LoggerFactory.getLogger("throwable-blocks");
    private static volatile Map<Block, Config.BlockSettings> blocks = Map.of();

    private ThrowableList() {}

    public static void rebuild(Config config) {
        Objects.requireNonNull(config, "config");
        Map<Block, Config.BlockSettings> resolved = new HashMap<>();
        config.blocks().forEach((id, settings) -> {
            Identifier key = Identifier.tryParse(id);
            if (key == null || !BuiltInRegistries.BLOCK.containsKey(key)) {
                LOGGER.info("Skipping {}: there's no such block in this game.", id);
                return;
            }
            resolved.put(BuiltInRegistries.BLOCK.getValue(key), settings);
        });
        blocks = Map.copyOf(resolved);
        LOGGER.info("{} blocks can be thrown.", resolved.values().stream().filter(Config.BlockSettings::throwable).count());
    }

    /** The settings to throw this block with, or null if it can't be thrown. */
    @Nullable
    public static Config.BlockSettings throwable(Block block) {
        Config.BlockSettings settings = blocks.get(block);
        return settings != null && settings.throwable() ? settings : null;
    }

    /** How this block acts when something thrown hits it; unlisted blocks are plain surfaces. */
    public static Config.BlockSettings surface(Block block) {
        return blocks.getOrDefault(block, Config.BlockSettings.DEFAULT);
    }
}
