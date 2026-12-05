package xyz.pyrehaven.throwableblocks;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * What a thrown block remembers while it flies: who threw it, whether it has already hit someone,
 * how much light it gives off (0 = none), where its light block is, and whether it just tapped a wall. Only kept in memory: a thrown block saved mid-flight (chunk unloads, server stops)
 * carries on as a normal falling block.
 */
public final class ThrownState {
    private final UUID owner;
    private final int lightLevel;
    private boolean hit;
    /** It tapped a wall last tick: its sideways speed is zeroed on the next move. */
    private boolean wallBounced;
    @Nullable
    private ThrowLight.LightHandle light;

    public ThrownState(UUID owner, int lightLevel) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.lightLevel = lightLevel;
    }

    public UUID owner() {
        return owner;
    }

    public boolean hit() {
        return hit;
    }

    public int lightLevel() {
        return lightLevel;
    }

    @Nullable
    public ThrowLight.LightHandle light() {
        return light;
    }

    void setLight(@Nullable ThrowLight.LightHandle light) {
        this.light = light;
    }

    boolean wallBounced() {
        return wallBounced;
    }

    void setWallBounced(boolean wallBounced) {
        this.wallBounced = wallBounced;
    }

    /** It has dropped onto someone; that only happens once. */
    public void markHit() {
        hit = true;
    }
}
