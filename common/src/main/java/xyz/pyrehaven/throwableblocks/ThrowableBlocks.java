package xyz.pyrehaven.throwableblocks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.nio.file.Path;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Start-up and wiring. Loader-free: the Fabric and NeoForge start-up classes implement
 * {@link Registrar} and forward their events to the {@code on...} hooks here. One config file, read
 * when the server has started; no commands.
 */
public final class ThrowableBlocks {
    /** The mod id (Fabric's, and the logger's name). */
    public static final String MOD_ID = "throwable-blocks";
    /** The NeoForge mod id: NeoForge ids can't contain "-". */
    public static final String NEOFORGE_MOD_ID = "throwable_blocks";

    private ThrowableBlocks() {}

    /** What each loader has to hook up. */
    public interface Registrar {
        void registerUseItem();

        /** Server-side chunk unloads only. */
        void registerChunkUnload(BiConsumer<ServerLevel, ChunkAccess> onUnload);

        /** Before the worlds are saved on shutdown. */
        void registerServerStopping(Runnable onStopping);

        /** Once the server is up: every mod's blocks are registered by then. */
        void registerServerStarted(Runnable onStarted);

        /** At the end of every server tick, on the server thread, after every level has ticked. */
        void registerServerTickEnd(Runnable onTickEnd);
    }

    /** Hooks everything up; the config in {@code configDir} is read when the server has started. */
    public static void start(Path configDir, Registrar registrar) {
        Objects.requireNonNull(registrar, "registrar");
        Path configFile = configDir.resolve(Config.FILE);
        registrar.registerUseItem();
        registrar.registerServerStarted(() -> Config.use(Config.load(configFile)));
        registrar.registerChunkUnload((level, chunk) -> {
            ThrowLight.releaseChunk(level, chunk);
            ThrowDisplay.releaseChunk(level, chunk);
        });
        // Displays let go of during the tick (often inside entity callbacks) are discarded here, at a safe point.
        registrar.registerServerTickEnd(ThrowDisplay::drain);
        registrar.registerServerStopping(() -> {
            ThrowLight.releaseAll();
            ThrowDisplay.releaseAll();
            Thrower.forgetThrows();
        });
    }

    /** Right-click with an item, not aimed at a block. PASS lets vanilla carry on as normal. */
    public static InteractionResult onUseItem(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            return Thrower.tryThrow(serverPlayer, hand);
        }
        return InteractionResult.PASS;
    }
}
