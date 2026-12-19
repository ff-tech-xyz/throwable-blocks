package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import xyz.pyrehaven.throwableblocks.DisplayEntity;

/**
 * Marks ThrowDisplay's block displays with the falling block they draw, and keeps them off disk:
 * one with an owner answers false to both of vanilla's save questions (shouldBeSaved for the
 * chunk's entity sections, save for the actual write), so a restart can't leave one behind.
 */
@Mixin(Display.BlockDisplay.class)
abstract class BlockDisplayMixin extends Display implements DisplayEntity {
    @Unique
    @Nullable
    private Entity throwableBlocks$owner;

    private BlockDisplayMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public Entity throwableBlocks$displayOwner() {
        return throwableBlocks$owner;
    }

    @Override
    public void throwableBlocks$setDisplayOwner(Entity owner) {
        throwableBlocks$owner = owner;
    }

    @Override
    public boolean shouldBeSaved() {
        return throwableBlocks$owner == null && super.shouldBeSaved();
    }

    @Override
    public boolean save(ValueOutput output) {
        return throwableBlocks$owner == null && super.save(output);
    }
}
