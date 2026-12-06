package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.Flight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;

/**
 * Runs Flight before vanilla moves thrown TNT (and counts down the fuse): impact, the held fuse, and
 * the timeout that drops held-fuse TNT as an item, which skips the rest of the tick. Untouched for normal TNT.
 */
@Mixin(PrimedTnt.class)
abstract class PrimedTntMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void throwableBlocks$beforeTick(CallbackInfo info) {
        ThrownEntity thrown = (ThrownEntity) this;
        if (thrown.throwableBlocks$thrown() != null && Flight.beforeTntTick((PrimedTnt) (Object) this, thrown)) {
            info.cancel();
        }
    }
}
