package xyz.pyrehaven.throwableblocks;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

import java.util.Objects;

/**
 * Start-up and wiring. Loader-free: the Fabric and NeoForge start-up classes implement
 * {@link Registrar} and forward their events to the {@code on...} hooks here. No config, no commands.
 */
public final class ThrowableBlocks {
    private ThrowableBlocks() {}

    /** What each loader has to hook up. */
    public interface Registrar {
        void registerUseItem();
    }

    public static void start(Registrar registrar) {
        Objects.requireNonNull(registrar, "registrar");
        registrar.registerUseItem();
    }

    /** Right-click with an item, not aimed at a block. PASS lets vanilla carry on as normal. */
    public static InteractionResult onUseItem(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            return Thrower.tryThrow(serverPlayer, hand);
        }
        return InteractionResult.PASS;
    }
}
