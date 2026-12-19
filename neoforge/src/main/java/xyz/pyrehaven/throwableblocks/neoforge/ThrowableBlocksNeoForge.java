package xyz.pyrehaven.throwableblocks.neoforge;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import xyz.pyrehaven.throwableblocks.ThrowableBlocks;

import java.util.function.BiConsumer;

/** NeoForge start-up: hooks NeoForge's events up to Throwable Blocks, the same ones Fabric uses. */
@Mod(ThrowableBlocks.NEOFORGE_MOD_ID)
public final class ThrowableBlocksNeoForge {
    public ThrowableBlocksNeoForge() {
        ThrowableBlocks.start(FMLPaths.CONFIGDIR.get(), new NeoForgeRegistrar(NeoForge.EVENT_BUS));
    }

    private record NeoForgeRegistrar(IEventBus gameBus) implements ThrowableBlocks.Registrar {
        @Override
        public void registerUseItem() {
            gameBus.addListener(PlayerInteractEvent.RightClickItem.class, event -> {
                InteractionResult result = ThrowableBlocks.onUseItem(event.getEntity(), event.getHand());
                // Same rule as Fabric: PASS lets vanilla carry on, anything else stops it.
                if (result != InteractionResult.PASS) {
                    event.setCancellationResult(result);
                    event.setCanceled(true);
                }
            });
        }

        @Override
        public void registerChunkUnload(BiConsumer<ServerLevel, ChunkAccess> onUnload) {
            gameBus.addListener(ChunkEvent.Unload.class, event -> {
                if (event.getLevel() instanceof ServerLevel level) {
                    onUnload.accept(level, event.getChunk());
                }
            });
        }

        @Override
        public void registerServerStopping(Runnable onStopping) {
            gameBus.addListener(ServerStoppingEvent.class, event -> onStopping.run());
        }

        @Override
        public void registerServerStarted(Runnable onStarted) {
            gameBus.addListener(ServerStartedEvent.class, event -> onStarted.run());
        }

        @Override
        public void registerServerTickEnd(Runnable onTickEnd) {
            gameBus.addListener(ServerTickEvent.Post.class, event -> onTickEnd.run());
        }
    }
}
