package xyz.pyrehaven.throwableblocks;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Start-up and wiring. Loader-free: the Fabric and NeoForge start-up classes implement
 * {@link Registrar} and forward their events to the {@code on...} hooks here.
 */
public final class ThrowableBlocks {
    public static final String CONFIG_FILE = "throwable-blocks.json";
    private static final Logger LOGGER = LoggerFactory.getLogger("throwable-blocks");

    private ThrowableBlocks() {}

    /** What each loader has to hook up. */
    public interface Registrar {
        void registerUseItem();

        void registerCommands(Path configPath);

        void registerServerStarted(Runnable onStarted);
    }

    /** Loads the config from the loader's config folder, then hooks everything up. */
    public static void start(Path configDir, Registrar registrar) {
        Objects.requireNonNull(registrar, "registrar");
        Path configPath = configDir.resolve(CONFIG_FILE);
        try {
            Config.load(configPath);
        } catch (IOException failure) {
            throw new UncheckedIOException("Couldn't read Throwable Blocks config " + configPath, failure);
        } catch (IllegalArgumentException problem) {
            throw new IllegalStateException(
                    "Throwable Blocks config " + configPath + " has a problem: " + problem.getMessage(), problem);
        }
        registrar.registerUseItem();
        registrar.registerCommands(configPath);
        registrar.registerServerStarted(() -> ThrowableList.rebuild(Config.current()));
    }

    /** Right-click with an item, not aimed at a block. PASS lets vanilla carry on as normal. */
    public static InteractionResult onUseItem(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            return Thrower.tryThrow(serverPlayer, hand);
        }
        return InteractionResult.PASS;
    }

    /** Adds /throwableblocks reload for operators. */
    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, Path configPath) {
        dispatcher.register(Commands.literal("throwableblocks")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload")
                        .executes(context -> reload(context.getSource(), configPath))));
    }

    private static int reload(CommandSourceStack source, Path configPath) {
        try {
            ThrowableList.rebuild(Config.reload(configPath));
            source.sendSuccess(() -> Component.literal("Throwable Blocks config reloaded."), true);
            return Command.SINGLE_SUCCESS;
        } catch (IllegalArgumentException | IOException failure) {
            LOGGER.warn("Throwable Blocks config reload failed, keeping the old settings", failure);
            source.sendFailure(Component.literal(
                    "Throwable Blocks config reload failed (old settings kept): " + failure.getMessage()));
            return 0;
        }
    }
}
