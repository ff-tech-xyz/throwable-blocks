package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.ThrowDisplay;
import xyz.pyrehaven.throwableblocks.ThrowLight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;
import xyz.pyrehaven.throwableblocks.ThrownState;

/**
 * The one place a thrown entity's ThrownState lives (falling blocks and primed TNT use it), and the
 * backstop that removes a thrown block's light and display whenever the entity is removed for any reason.
 */
@Mixin(Entity.class)
abstract class EntityThrownMixin implements ThrownEntity {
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

    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void throwableBlocks$onRemoved(Entity.RemovalReason reason, CallbackInfo info) {
        if (throwableBlocks$state != null) {
            ThrowLight.release(throwableBlocks$state);
            ThrowDisplay.release(throwableBlocks$state);
        }
    }
}
