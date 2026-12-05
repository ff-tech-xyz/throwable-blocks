package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import xyz.pyrehaven.throwableblocks.ThrownEntity;
import xyz.pyrehaven.throwableblocks.ThrownState;

/** The one place a thrown entity's ThrownState lives (falling blocks and primed TNT use it). */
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
}
