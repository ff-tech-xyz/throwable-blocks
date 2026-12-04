package xyz.pyrehaven.throwableblocks;

import org.jetbrains.annotations.Nullable;

/**
 * Added to falling blocks and primed TNT by the mixins, so a thrown one can carry its
 * {@link ThrownState}. Entities that weren't thrown return {@code null}.
 */
public interface ThrownEntity {
    @Nullable
    ThrownState throwableBlocks$thrown();

    void throwableBlocks$setThrown(ThrownState state);
}
