package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xyz.pyrehaven.throwableblocks.DisplayEntity;

/**
 * Marks ThrowDisplay's displays with the falling block they draw, and keeps them off disk: an
 * entity with an owner here answers false to both of vanilla's save questions (shouldBeSaved for
 * the chunk's entity sections, save for the actual write), so a restart can't leave one behind.
 */
@Mixin(Entity.class)
abstract class EntityDisplayMixin implements DisplayEntity {
    @Unique
    private Entity throwableBlocks$owner;

    @Override
    public Entity throwableBlocks$displayOwner() {
        return throwableBlocks$owner;
    }

    @Override
    public void throwableBlocks$setDisplayOwner(Entity owner) {
        throwableBlocks$owner = owner;
    }

    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void throwableBlocks$notSaved(CallbackInfoReturnable<Boolean> info) {
        if (throwableBlocks$owner != null) {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void throwableBlocks$notWritten(ValueOutput output, CallbackInfoReturnable<Boolean> info) {
        if (throwableBlocks$owner != null) {
            info.setReturnValue(false);
        }
    }
}
