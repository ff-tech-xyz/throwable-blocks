package xyz.pyrehaven.throwableblocks;

import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Added to block displays by {@code BlockDisplayMixin}: on a {@link ThrowDisplay} display it is the
 * thrown falling block it draws, and such a display is never saved. Null for every other block display.
 */
public interface DisplayEntity {
    @Nullable
    Entity throwableBlocks$displayOwner();

    void throwableBlocks$setDisplayOwner(Entity owner);
}
