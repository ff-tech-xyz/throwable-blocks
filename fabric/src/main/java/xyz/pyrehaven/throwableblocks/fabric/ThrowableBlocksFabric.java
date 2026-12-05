package xyz.pyrehaven.throwableblocks.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import xyz.pyrehaven.throwableblocks.ThrowableBlocks;

/** Fabric start-up: hooks Fabric API events up to Throwable Blocks. */
public final class ThrowableBlocksFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ThrowableBlocks.start(FabricRegistrar.INSTANCE);
    }

    enum FabricRegistrar implements ThrowableBlocks.Registrar {
        INSTANCE;

        @Override
        public void registerUseItem() {
            UseItemCallback.EVENT.register((player, level, hand) -> ThrowableBlocks.onUseItem(player, hand));
        }
    }
}
