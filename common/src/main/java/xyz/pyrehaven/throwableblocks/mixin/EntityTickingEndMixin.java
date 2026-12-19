package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.ThrowDisplay;
import xyz.pyrehaven.throwableblocks.ThrowLight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;
import xyz.pyrehaven.throwableblocks.ThrownState;

/**
 * A thrown block stops ticking when its chunk stops ticking (the player logs out or walks away),
 * which comes before the chunk is unloaded and saved. Its light is removed right then, while the
 * chunk is still loaded and the light engine can still clear the glow; if the block starts ticking
 * again, the next tick puts the light back. A thrown block's display goes too, and comes back the same way.
 * The display is only let go of here and discarded at the end of the server tick: discarding an
 * entity inside this callback deadlocks with mods that lock entities while removing them.
 */
@Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
abstract class EntityTickingEndMixin {
    @Inject(method = "onTickingEnd(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
    private void throwableBlocks$onTickingEnd(Entity entity, CallbackInfo info) {
        ThrownState state = entity instanceof ThrownEntity thrown ? thrown.throwableBlocks$thrown() : null;
        if (state != null) {
            ThrowLight.release(state);
            ThrowDisplay.release(state);
        }
    }
}
