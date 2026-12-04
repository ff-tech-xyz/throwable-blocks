package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.Flight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;
import xyz.pyrehaven.throwableblocks.ThrownState;

/** Lets primed TNT carry its ThrownState and runs Flight before vanilla moves it (and counts down the fuse). Untouched for normal TNT. */
@Mixin(PrimedTnt.class)
abstract class PrimedTntMixin implements ThrownEntity {
    @Unique
    private ThrownState throwableBlocks$state;

    @Override
    public ThrownState throwableBlocks$thrown() {
        return throwableBlocks$state;
    }

    @Override
    public void throwableBlocks$setThrown(ThrownState state) {
        throwableBlocks$state = state;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void throwableBlocks$beforeTick(CallbackInfo info) {
        if (throwableBlocks$state != null) {
            Flight.beforeTick((Entity) (Object) this, this);
        }
    }
}
