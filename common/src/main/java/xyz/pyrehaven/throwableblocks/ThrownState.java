package xyz.pyrehaven.throwableblocks;

import java.util.Objects;
import java.util.UUID;

/**
 * What a thrown block remembers while it flies: who threw it, how hard a direct hit is, and
 * whether it has already hit someone. Only kept in memory: a thrown block saved mid-flight
 * (chunk unloads, server stops) carries on as a normal falling block.
 */
public record ThrownState(UUID owner, float damage, boolean hit) {
    public ThrownState {
        Objects.requireNonNull(owner, "owner");
    }

    public ThrownState afterHit() {
        return new ThrownState(owner, damage, true);
    }
}
