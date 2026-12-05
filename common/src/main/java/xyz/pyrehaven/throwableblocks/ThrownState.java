package xyz.pyrehaven.throwableblocks;

import java.util.Objects;
import java.util.UUID;

/**
 * What a thrown block remembers while it flies: who threw it and whether it has already hit
 * someone. Only kept in memory: a thrown block saved mid-flight (chunk unloads, server stops)
 * carries on as a normal falling block.
 */
public final class ThrownState {
    private final UUID owner;
    private boolean hit;

    public ThrownState(UUID owner) {
        this.owner = Objects.requireNonNull(owner, "owner");
    }

    public UUID owner() {
        return owner;
    }

    public boolean hit() {
        return hit;
    }

    /** It has dropped onto someone; that only happens once. */
    public void markHit() {
        hit = true;
    }
}
