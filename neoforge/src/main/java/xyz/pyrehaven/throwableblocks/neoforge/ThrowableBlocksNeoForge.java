package xyz.pyrehaven.throwableblocks.neoforge;

import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import xyz.pyrehaven.throwableblocks.ThrowableBlocks;

/** NeoForge start-up: hooks NeoForge's events up to Throwable Blocks, the same ones Fabric uses. */
@Mod("throwable_blocks")
public final class ThrowableBlocksNeoForge {
    public ThrowableBlocksNeoForge(IEventBus modBus) {
        ThrowableBlocks.start(new NeoForgeRegistrar(NeoForge.EVENT_BUS));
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
    }
}
