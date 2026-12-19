package xyz.pyrehaven.throwableblocks.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import xyz.pyrehaven.throwableblocks.ThrowableBlocks;

import java.util.function.BiConsumer;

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
        public void registerChunkUnload(BiConsumer<ServerLevel, ChunkAccess> onUnload) {
            ServerChunkEvents.CHUNK_UNLOAD.register(onUnload::accept);
        }

        @Override
        public void registerServerStopping(Runnable onStopping) {
            ServerLifecycleEvents.SERVER_STOPPING.register(server -> onStopping.run());
        }

        @Override
        public void registerServerStarted(Runnable onStarted) {
            ServerLifecycleEvents.SERVER_STARTED.register(server -> onStarted.run());
        }

        @Override
        public void registerServerTickEnd(Runnable onTickEnd) {
            ServerTickEvents.END_SERVER_TICK.register(server -> onTickEnd.run());
        }
    }
}
