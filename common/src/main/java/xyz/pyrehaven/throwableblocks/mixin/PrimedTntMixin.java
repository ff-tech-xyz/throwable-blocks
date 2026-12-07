package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.item.PrimedTnt;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.Flight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;
import xyz.pyrehaven.throwableblocks.ThrownState;

/**
 * Carries thrown TNT's {@link ThrownState} and runs Flight before vanilla moves it (and counts down
 * the fuse): impact, the held fuse, and the timeout that drops held-fuse TNT as an item, which skips
 * the rest of the tick. Untouched for normal TNT. Thrown TNT has no light or display to clean up.
 */
@Mixin(PrimedTnt.class)
abstract class PrimedTntMixin implements ThrownEntity {
    @Unique
    @Nullable
    private ThrownState throwableBlocks$state;

    @Override
    public ThrownState throwableBlocks$thrown() {
        return throwableBlocks$state;
    }

    @Override
    public void throwableBlocks$setThrown(ThrownState state) {
        throwableBlocks$state = state;
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void throwableBlocks$beforeTick(CallbackInfo info) {
        if (throwableBlocks$state != null && Flight.beforeTntTick((PrimedTnt) (Object) this, this)) {
            info.cancel();
        }
    }
}
