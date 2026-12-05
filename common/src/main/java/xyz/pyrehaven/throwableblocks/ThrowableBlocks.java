package xyz.pyrehaven.throwableblocks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Start-up and wiring. Loader-free: the Fabric and NeoForge start-up classes implement
 * {@link Registrar} and forward their events to the {@code on...} hooks here. No config, no commands.
 */
public final class ThrowableBlocks {
    private ThrowableBlocks() {}

    /** What each loader has to hook up. */
    public interface Registrar {
        void registerUseItem();

        /** Server-side chunk unloads only. */
        void registerChunkUnload(BiConsumer<ServerLevel, ChunkAccess> onUnload);

        /** Before the worlds are saved on shutdown. */
        void registerServerStopping(Runnable onStopping);
    }

    public static void start(Registrar registrar) {
        Objects.requireNonNull(registrar, "registrar");
        registrar.registerUseItem();
        registrar.registerChunkUnload(ThrowLight::releaseChunk);
        registrar.registerServerStopping(ThrowLight::releaseAll);
    }

    /** Right-click with an item, not aimed at a block. PASS lets vanilla carry on as normal. */
    public static InteractionResult onUseItem(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            return Thrower.tryThrow(serverPlayer, hand);
        }
        return InteractionResult.PASS;
    }
}
