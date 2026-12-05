package xyz.pyrehaven.throwableblocks;

import org.jetbrains.annotations.Nullable;

/**
 * Added to every entity by {@code EntityThrownMixin}, so a thrown falling block or primed TNT can
 * carry its {@link ThrownState}. Entities that weren't thrown return {@code null}.
 */
public interface ThrownEntity {
    @Nullable
    ThrownState throwableBlocks$thrown();

    void throwableBlocks$setThrown(ThrownState state);
}
