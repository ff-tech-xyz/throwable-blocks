package xyz.pyrehaven.throwableblocks;

import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Added to every entity by {@code EntityDisplayMixin}: on a {@link ThrowDisplay} display it is the
 * thrown falling block it draws. Any entity with an owner here is never saved. Null for every other entity.
 */
public interface DisplayEntity {
    @Nullable
    Entity throwableBlocks$displayOwner();

    void throwableBlocks$setDisplayOwner(Entity owner);
}
