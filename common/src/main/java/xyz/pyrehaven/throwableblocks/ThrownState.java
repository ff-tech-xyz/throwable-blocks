package xyz.pyrehaven.throwableblocks;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * What a thrown block remembers while it flies: who threw it, whether it has already hit someone,
 * how much light it gives off (0 = none), where its light block is, the display drawing it (dripstone), whether it just tapped a wall,
 * and for primed TNT how its fuse and impact work. Only kept in memory: a thrown block saved mid-flight (chunk unloads, server stops)
 * carries on as a normal falling block.
 */
public final class ThrownState {
    private final UUID owner;
    private final int lightLevel;
    /** How a thrown primed TNT behaves; null for anything else. */
    @Nullable
    private final Thrower.TntMode tntMode;
    private boolean hit;
    /** It tapped a wall last tick: its sideways speed is zeroed on the next move. */
    private boolean wallBounced;
    @Nullable
    private ThrowLight.LightHandle light;
    /** The block_display drawing it instead of the falling block (thrown dripstone only). */
    @Nullable
    private ThrowDisplay.Shown display;

    public ThrownState(UUID owner, int lightLevel) {
        this(owner, lightLevel, null);
    }

    public ThrownState(UUID owner, int lightLevel, @Nullable Thrower.TntMode tntMode) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.lightLevel = lightLevel;
        this.tntMode = tntMode;
    }

    @Nullable
    public Thrower.TntMode tntMode() {
        return tntMode;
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

    @Nullable
    ThrowDisplay.Shown display() {
        return display;
    }

    void setDisplay(@Nullable ThrowDisplay.Shown display) {
        this.display = display;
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
