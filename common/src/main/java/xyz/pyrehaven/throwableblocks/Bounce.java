package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a thrown falling block does with whatever it hit this tick, right after vanilla moves it:
 * honey first ({@link Surface#stick}), then a full bounce only with slime (a thrown slime block off
 * anything, any block off a slime face; never a heavy one), a tiny tap back off any other wall
 * ({@link #wallCap}) and then straight down it, no bounce off other floors and ceilings, and the
 * floor rule ({@link Surface#groundSpeed}: stop dead, or slide on ice). While it settle-slides
 * ({@link SettleSlide}) walls only stop it and the floor doesn't. A slime bounce gets a tiny random
 * kick ({@link Jitter}).
 */
public final class Bounce {
    /** Full (slime) bounces weaker than this die out instead of jittering forever. */
    private static final double SMALLEST_BOUNCE = 0.06;
    /** Share of the speed a wall tap sends back. */
    private static final double WALL_SHARE = 0.2;
    /** Most a wall tap sends a block back (blocks per tick, and so blocks: it lasts one tick). */
    static final double WALL_BOUNCE = 0.25;
    /** Most a wall tap sends the heaviest blocks back: one pixel. */
    static final double HEAVY_WALL_BOUNCE = 1.0 / 16.0;
    /** Wall taps smaller than this are no tap at all. */
    private static final double SMALLEST_WALL_BOUNCE = 0.005;

    private Bounce() {}

    /**
     * What one blocked direction does: {@code speed} is the new speed on that axis, {@code kicks}
     * says it was a real full (slime) bounce, which gets a {@link Jitter} kick, and {@code wallTap}
     * says it was an ordinary wall hit, so sideways speed is dropped next tick.
     */
    record AxisHit(double speed, boolean kicks, boolean wallTap) {}

    /**
     * Runs right after vanilla moves the block each tick. {@code before} is the motion it tried to
     * move with, so bounces can send that speed back the way it came.
     */
    public static void afterMove(FallingBlockEntity block, Vec3 before) {
        if (!(block.level() instanceof ServerLevel level) || block.isRemoved()) {
            return;
        }
        ThrownState state = Landing.stateOf(block);
        Landing.timeOut(block);
        if (Surface.stick(level, block, state)) {
            return;
        }
        // Not sticky, or the cell can't take it: the normal rules.

        Throwables.Kind kind = Throwables.kindOf(block.getBlockState());
        Throwables.Weight weight = kind.weight();
        Vec3 after = block.getDeltaMovement();
        double x = after.x;
        double y = after.y;
        double z = after.z;
        boolean kicks = false;
        boolean wallTap = false;
        boolean changed = false;

        if (block.verticalCollisionBelow && before.y < 0) {
            AxisHit hit = axisHit(before.y, bounciness(level, block, weight, Direction.DOWN), weight, false);
            y = hit.speed();
            kicks = hit.kicks();
        } else if (block.verticalCollision && !block.verticalCollisionBelow && before.y > 0) {
            AxisHit hit = axisHit(before.y, bounciness(level, block, weight, Direction.UP), weight, false);
            y = hit.speed();
            kicks = hit.kicks();
        }
        if (kicks) {
            // A real slime bounce: it is flying again, so whatever spot it was settling toward is forgotten.
            state.clearSettle();
        }
        // While settle-sliding, walls only stop it (vanilla's own collision); no tap, no zeroing after.
        boolean settling = state.settling();
        if (block.horizontalCollision && !settling) {
            if (after.x == 0 && before.x != 0) {
                AxisHit hit = axisHit(before.x, bounciness(level, block, weight, side(Direction.Axis.X, before.x)), weight, true);
                x = hit.speed();
                kicks |= hit.kicks();
                wallTap |= hit.wallTap();
                changed = true;
            }
            if (after.z == 0 && before.z != 0) {
                AxisHit hit = axisHit(before.z, bounciness(level, block, weight, side(Direction.Axis.Z, before.z)), weight, true);
                z = hit.speed();
                kicks |= hit.kicks();
                wallTap |= hit.wallTap();
                changed = true;
            }
            if (kicks) {
                state.clearSettle();
            }
        }
        // Only a real slime bounce gets a fresh tiny sideways kick, so even a straight drop comes off at an angle.
        Jitter.Flat kick = kicks ? Jitter.kick(block.getRandom(), Jitter.JITTER) : Jitter.Flat.ZERO;
        x += kick.x();
        z += kick.z();

        // A wall tap moves it back for one tick, then all sideways speed goes; a new tap on that tick starts over.
        boolean zeroNow = !settling && state.wallBounced() && !wallTap;
        state.setWallBounced(!settling && wallTap);
        if (zeroNow) {
            // Tapped a wall last tick and has moved back off it: now straight down.
            x = 0.0;
            z = 0.0;
            changed = true;
        } else if (!settling && !wallTap && block.onGround() && y <= 0) {
            // The floor rule: stops dead, or slides on ice. Never on a wall-tap tick or while settle-sliding.
            double speed = Math.sqrt(x * x + z * z);
            double kept = Surface.groundSpeed(speed, Surface.floorFriction(level, block), weight);
            x = speed > 0 ? x * kept / speed : 0.0;
            z = speed > 0 ? z * kept / speed : 0.0;
            // A block sliding on ice drifts a little off its line; a stopping one is left to stop.
            if (kept > Surface.STOPPED_SPEED) {
                Jitter.Flat turned = Jitter.rotate(x, z, block.getRandom(), Jitter.MAX_ANGLE);
                x = turned.x();
                z = turned.z();
            }
        }
        block.setDeltaMovement(x, y, z);
        if (kicks || changed) {
            tellPlayers(block);
        }
    }

    /**
     * What a hit does to the speed on one axis. With a full (slime) share it bounces back with that
     * share; otherwise a wall gives the tiny {@link #wallBack} tap and a floor or ceiling stops it.
     */
    static AxisHit axisHit(double speed, double share, Throwables.Weight weight, boolean wall) {
        if (!weight.heavy() && share > 0.0) {
            double back = bounceBack(speed, share);
            return new AxisHit(back, back != 0.0, false);
        }
        if (wall) {
            return new AxisHit(wallBack(speed, wallCap(weight)), false, true);
        }
        return new AxisHit(0.0, false, false);
    }

    /**
     * The tiny bounce off an ordinary wall: a fifth of the speed, back the way it came, at most
     * {@code cap} (see {@link #wallCap}). It lasts one tick, so this is also how far it moves back.
     * Below {@link #SMALLEST_WALL_BOUNCE} it is none at all.
     */
    static double wallBack(double speed, double cap) {
        double back = Math.min(cap, Math.abs(speed) * WALL_SHARE);
        return back < SMALLEST_WALL_BOUNCE ? 0.0 : -Math.signum(speed) * back;
    }

    /**
     * The most a wall tap sends a block back: {@link #WALL_BOUNCE} up to {@link Throwables.Weight#NORMAL}
     * (sand, gravel), then evenly down to {@link #HEAVY_WALL_BOUNCE} at {@link Throwables.Weight#HEAVY} (anvil).
     */
    static double wallCap(Throwables.Weight weight) {
        return Throwables.lerp(WALL_BOUNCE, HEAVY_WALL_BOUNCE, weight.hardShare());
    }

    /** A full bounce: reverses a speed and keeps {@code share} of it; tiny bounces become a full stop. */
    static double bounceBack(double speed, double share) {
        double back = -speed * share;
        return Math.abs(back) < SMALLEST_BOUNCE ? 0.0 : back;
    }

    /**
     * The full-bounce share off whatever it hit on one side: slime's if a slime block touches that
     * face or the thrown block is slime, else 0 (an ordinary hit). Heavy blocks never full-bounce.
     */
    private static double bounciness(ServerLevel level, FallingBlockEntity block, Throwables.Weight weight, Direction side) {
        if (weight.heavy()) {
            return 0.0;
        }
        double bounciest = Throwables.slimeBounce(block.getBlockState().getBlock());
        AABB box = block.getBoundingBox();
        double margin = Surface.TOUCH_MARGIN;
        AABB face = switch (side) {
            case DOWN -> new AABB(box.minX, box.minY - margin, box.minZ, box.maxX, box.minY, box.maxZ);
            case UP -> new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + margin, box.maxZ);
            case WEST -> new AABB(box.minX - margin, box.minY, box.minZ, box.minX, box.maxY, box.maxZ);
            case EAST -> new AABB(box.maxX, box.minY, box.minZ, box.maxX + margin, box.maxY, box.maxZ);
            case NORTH -> new AABB(box.minX, box.minY, box.minZ - margin, box.maxX, box.maxY, box.minZ);
            case SOUTH -> new AABB(box.minX, box.minY, box.maxZ, box.maxX, box.maxY, box.maxZ + margin);
        };
        for (BlockPos pos : BlockPos.betweenClosed(face)) {
            BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty()) {
                bounciest = Math.max(bounciest, Throwables.slimeBounce(state.getBlock()));
            }
        }
        return bounciest;
    }

    private static Direction side(Direction.Axis axis, double speed) {
        return Direction.fromAxisAndDirection(axis,
                speed > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }

    /** push(0, 0, 0) changes nothing but marks the new motion to be sent to watching players. */
    static void tellPlayers(FallingBlockEntity block) {
        block.push(0.0, 0.0, 0.0);
    }
}
