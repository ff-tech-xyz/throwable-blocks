package xyz.pyrehaven.throwableblocks.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import xyz.pyrehaven.throwableblocks.ThrowableBlocks;

import java.nio.file.Path;

/** Fabric start-up: hooks Fabric API events up to Throwable Blocks. */
public final class ThrowableBlocksFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ThrowableBlocks.start(FabricLoader.getInstance().getConfigDir(), FabricRegistrar.INSTANCE);
    }

    enum FabricRegistrar implements ThrowableBlocks.Registrar {
        INSTANCE;

        @Override
        public void registerUseItem() {
            UseItemCallback.EVENT.register((player, level, hand) -> ThrowableBlocks.onUseItem(player, hand));
        }

        @Override
        public void registerCommands(Path configPath) {
            CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                    ThrowableBlocks.registerCommands(dispatcher, configPath));
        }

        @Override
        public void registerServerStarted(Runnable onStarted) {
            ServerLifecycleEvents.SERVER_STARTED.register(server -> onStarted.run());
        }
    }
}
