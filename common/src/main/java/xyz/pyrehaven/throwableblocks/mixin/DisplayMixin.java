package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.DisplayEntity;
import xyz.pyrehaven.throwableblocks.ThrowDisplay;

/**
 * A ThrowDisplay block display checks every tick that its falling block still exists; if not, it is
 * queued to be discarded at the end of the server tick (never discarded inside its own tick).
 */
@Mixin(Display.class)
abstract class DisplayMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void throwableBlocks$checkOwner(CallbackInfo info) {
        Entity owner = (Object) this instanceof DisplayEntity shown ? shown.throwableBlocks$displayOwner() : null;
        if (owner != null) {
            ThrowDisplay.checkOwner((Entity) (Object) this, owner);
        }
    }
}
