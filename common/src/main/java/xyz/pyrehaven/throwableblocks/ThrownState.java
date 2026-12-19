package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * What a thrown block remembers while it flies: who threw it (whose permission it lands with),
 * whether it has already hit someone, how much light it gives off (0 = none) and where its light
 * block is, the display drawing it and how that display is turned, whether it just tapped a wall,
 * for primed TNT how its fuse and impact work, and, once it has stopped somewhere it can't be
 * placed, the spot it is sliding to ({@link SettleSlide}). Only kept in memory: a thrown block
 * saved mid-flight (chunk unloads, server stops) carries on as a normal falling block.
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
    /** The cell it is sliding (or hopping) to after stopping where it can't be placed; null if none. */
    @Nullable
    private BlockPos settleTarget;
    /** Where it was the last time the settle slide looked (NaN: not yet), to see whether it moves. */
    private double settleX = Double.NaN;
    private double settleZ = Double.NaN;
    /** Ticks in a row the settle slide has barely moved it. */
    private int stuckTicks;
    /** The block_display drawing it instead of the falling block (column-offset and pointable blocks), or null. */
    @Nullable
    private volatile ThrowDisplay.Shown display;
    /** For a pointable block: the way its displayed (base) pose points, and the rotation last sent to the display. */
    @Nullable
    private org.joml.Vector3fc pointing;
    private org.joml.Quaternionf sentRotation = new org.joml.Quaternionf();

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
        synchronized (this) {
            this.display = display;
        }
    }

    /** Forgets the display and returns it, in one step, so two threads letting go never both get it. */
    @Nullable
    ThrowDisplay.Shown takeDisplay() {
        synchronized (this) {
            ThrowDisplay.Shown shown = display;
            display = null;
            return shown;
        }
    }

    @Nullable
    org.joml.Vector3fc pointing() {
        return pointing;
    }

    org.joml.Quaternionf sentRotation() {
        return sentRotation;
    }

    void setPointing(@Nullable org.joml.Vector3fc pointing, org.joml.Quaternionf sentRotation) {
        this.pointing = pointing;
        this.sentRotation = sentRotation;
    }

    boolean wallBounced() {
        return wallBounced;
    }

    void setWallBounced(boolean wallBounced) {
        this.wallBounced = wallBounced;
    }

    @Nullable
    BlockPos settleTarget() {
        return settleTarget;
    }

    /** It is sliding or hopping toward a spot that will hold it. */
    boolean settling() {
        return settleTarget != null;
    }

    int stuckTicks() {
        return stuckTicks;
    }

    /** How far it has moved sideways since the settle slide last looked; infinite the first time. */
    double settleMoved(double x, double z) {
        return Double.isNaN(settleX) ? Double.POSITIVE_INFINITY : Math.hypot(x - settleX, z - settleZ);
    }

    /** Remembers the spot it is heading for, where it is now and how long it has been stuck. */
    void settle(BlockPos target, double x, double z, int stuckTicks) {
        this.settleTarget = target;
        this.settleX = x;
        this.settleZ = z;
        this.stuckTicks = stuckTicks;
    }

    /** It has been placed, bounced off slime, or handed to vanilla: no spot to head for any more. */
    void clearSettle() {
        settleTarget = null;
        settleX = Double.NaN;
        settleZ = Double.NaN;
        stuckTicks = 0;
    }

    /** It has dropped onto someone; that only happens once. */
    public void markHit() {
        hit = true;
    }
}
