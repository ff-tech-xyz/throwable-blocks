package xyz.pyrehaven.throwableblocks.neoforge;

import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import xyz.pyrehaven.throwableblocks.ThrowableBlocks;

import java.nio.file.Path;

/** NeoForge start-up: hooks NeoForge's events up to Throwable Blocks, the same ones Fabric uses. */
@Mod("throwable_blocks")
public final class ThrowableBlocksNeoForge {
    public ThrowableBlocksNeoForge(IEventBus modBus) {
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
        public void registerCommands(Path configPath) {
            gameBus.addListener(RegisterCommandsEvent.class, event ->
                    ThrowableBlocks.registerCommands(event.getDispatcher(), configPath));
        }

        @Override
        public void registerServerStarted(Runnable onStarted) {
            gameBus.addListener(ServerStartedEvent.class, event -> onStarted.run());
        }
    }
}
