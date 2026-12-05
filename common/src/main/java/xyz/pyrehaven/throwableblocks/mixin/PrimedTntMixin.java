package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.Flight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;

/** Runs Flight before vanilla moves thrown TNT (and counts down the fuse). Untouched for normal TNT. */
@Mixin(PrimedTnt.class)
abstract class PrimedTntMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void throwableBlocks$beforeTick(CallbackInfo info) {
        ThrownEntity thrown = (ThrownEntity) this;
        if (thrown.throwableBlocks$thrown() != null) {
            Flight.beforeTick((Entity) (Object) this, thrown);
        }
    }
}
