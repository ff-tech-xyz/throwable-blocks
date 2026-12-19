package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A thrown block that has stopped where it can't be placed (a slab, a torch, an edge) picks the
 * nearest spot that holds it, once, and remembers it in {@link ThrownState}. It then slides along
 * the ground toward that spot's centre (only gravity, so it drops off an edge),
 * {@link #SETTLE_MIN_SPEED} to {@link #SETTLE_MAX_SPEED} blocks a tick and slower near the spot,
 * never past its centre. Only a light block that can't slide hops (lower the heavier it is,
 * {@link #hopScale}): when the spot is a step up, or after {@link #STUCK_TICKS} ticks without
 * progress. Only blocks whose hop clears a step look a step up ({@link #climbs}); heavy blocks
 * never hop, they pick again. The spot is only picked again when it stops holding the block or is
 * out of reach, so it doesn't ping-pong between corners. Ties and hops carry a tiny {@link Jitter}.
 */
final class SettleSlide {
    /** Slowest settle slide (blocks per tick), unless the spot's centre is even closer. */
    static final double SETTLE_MIN_SPEED = 0.1;
    /** Fastest settle slide (blocks per tick). */
    static final double SETTLE_MAX_SPEED = 0.2;
    /** Settle slide speed per block still to go, between the two limits above. */
    private static final double SETTLE_GAIN = 0.25;
    /**
     * Sideways speed of a hop toward the spot: this much per block still to go, between
     * {@link #HOP_PUSH_MIN} and {@link #HOP_PUSH_MAX} blocks a tick, so a hop comes down about on it.
     */
    private static final double HOP_PUSH_GAIN = 0.12;
    private static final double HOP_PUSH_MIN = 0.1;
    private static final double HOP_PUSH_MAX = 0.3;
    /** Moving less than this (blocks) in a tick of settle slide counts as no progress. */
    static final double NO_PROGRESS = 0.01;
    /** Ticks in a row with no progress before a light block hops (a heavy one picks again). */
    static final int STUCK_TICKS = 3;
    /** Upward speed of the small hop over a level or lower spot, and up onto a step. */
    static final double HOP = 0.32;
    static final double STEP_HOP = 0.45;
    /** How high a hop must rise to get onto a step (a full block). */
    static final double STEP_HEIGHT = 1.0;
    /** Vanilla's falling-block gravity per tick. */
    static final double GRAVITY = 0.04;
    /** How far around itself a stuck block looks for somewhere to land. */
    private static final int SEARCH_RADIUS = 2;
    /** {@link #climbs} by weight, worked out once per weight (there are only a few). */
    private static final Map<Throwables.Weight, Boolean> CLIMBS = new ConcurrentHashMap<>();

    private SettleSlide() {}

    /**
     * One tick of heading for a spot that holds the block, picked once and remembered; false if there
     * is none within reach. It slides (y 0, just gravity) unless it must hop.
     */
    static boolean toward(ServerLevel level, FallingBlockEntity block, ThrownState state, BlockPos here,
                          Throwables.Weight weight) {
        boolean heavy = weight.heavy();
        boolean climbs = climbs(weight);
        Vec3 from = block.position();
        // Ticks in a row without progress (the first look counts as moving).
        int stuck = state.settleMoved(from.x, from.z) < NO_PROGRESS ? state.stuckTicks() + 1 : 0;
        BlockPos target = state.settleTarget();
        // Keep the remembered spot while it still holds the block and is within reach; a heavy block
        // that is stuck can't hop, so it picks again instead.
        boolean keep = target != null && Landing.canPlace(level, block.getBlockState(), target)
                && inReach(target.getX() - here.getX(), target.getY() - here.getY(), target.getZ() - here.getZ(), climbs)
                && !(heavy && stuck >= STUCK_TICKS);
        if (!keep) {
            target = nearestPlaceable(level, block.getBlockState(), here, climbs, block.getRandom());
            if (target == null) {
                return false;
            }
            stuck = 0;
        }
        Vec3 to = Vec3.atBottomCenterOf(target);
        boolean stepUp = target.getY() > here.getY();
        if (!heavy && (stepUp || stuck >= STUCK_TICKS)) {
            // It can't slide there (a step up, or caught on something): the small hop, lower the
            // heavier it is, aimed a touch off the line; then back to sliding.
            Vec3 direction = new Vec3(to.x - from.x, 0, to.z - from.z);
            double distance = direction.length();
            Vec3 sideways = distance < 1.0E-4 ? Vec3.ZERO
                    : direction.scale(Math.clamp(distance * HOP_PUSH_GAIN, HOP_PUSH_MIN, HOP_PUSH_MAX) / distance);
            Jitter.Flat push = Jitter.rotate(sideways.x, sideways.z, block.getRandom(), Jitter.MAX_ANGLE);
            block.setDeltaMovement(push.x(), hopSpeed(stepUp, weight), push.z());
            stuck = 0;
        } else {
            Jitter.Flat step = settleStep(from.x, from.z, to.x, to.z);
            if (stuck > 0) {
                // Barely moved last tick: a tiny turn to work it off whatever it is caught on.
                step = Jitter.rotate(step.x(), step.z(), block.getRandom(), Jitter.MAX_ANGLE);
            }
            block.setDeltaMovement(step.x(), 0.0, step.z());
        }
        state.settle(target, from.x, from.z, stuck);
        Bounce.tellPlayers(block);
        return true;
    }

    /**
     * One tick of settle slide from (fromX, fromZ) toward the spot's centre: straight at it, a speed
     * of a quarter of the distance between {@link #SETTLE_MIN_SPEED} and {@link #SETTLE_MAX_SPEED},
     * but never more than the distance left, so it can't overshoot. Zero once it is there.
     */
    static Jitter.Flat settleStep(double fromX, double fromZ, double targetX, double targetZ) {
        double dx = targetX - fromX;
        double dz = targetZ - fromZ;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 1.0E-4) {
            return Jitter.Flat.ZERO;
        }
        double speed = Math.min(distance, Math.clamp(distance * SETTLE_GAIN, SETTLE_MIN_SPEED, SETTLE_MAX_SPEED));
        return new Jitter.Flat(dx * speed / distance, dz * speed / distance);
    }

    /**
     * Whether a spot this far from the block's cell is one the search could have picked from here;
     * {@code climbs} is {@link #climbs} (false: only level or one step down).
     */
    static boolean inReach(int dx, int dy, int dz, boolean climbs) {
        boolean level = climbs ? Math.abs(dy) <= 1 : dy == 0 || dy == -1;
        return level && Math.abs(dx) <= SEARCH_RADIUS && Math.abs(dz) <= SEARCH_RADIUS && (dx != 0 || dz != 0);
    }

    /**
     * Share of the base hop speed a block of this weight hops with: 1 for the lightest (sand), down
     * evenly to 0 at {@link Throwables.Weight#HEAVY}, which never hops anyway.
     */
    static double hopScale(Throwables.Weight weight) {
        return Math.clamp((Throwables.Weight.HEAVY.value() - weight.value()) / 2.0, 0.0, 1.0);
    }

    /** Upward speed of a hop: the step hop when the spot is higher, else the small hop, scaled by weight. */
    static double hopSpeed(boolean stepUp, Throwables.Weight weight) {
        return (stepUp ? STEP_HOP : HOP) * hopScale(weight);
    }

    /**
     * How high a falling block launched upward at {@code speed} rises, with vanilla's falling-block
     * physics (gravity first, then the move, then air drag, every tick).
     */
    static double rise(double speed) {
        double height = 0.0;
        double v = speed;
        for (int tick = 0; tick < 200; tick++) {
            v -= GRAVITY;
            if (v <= 0.0) {
                break;
            }
            height += v;
            v *= Surface.AIR_DRAG;
        }
        return height;
    }

    /**
     * Whether its step hop gets it onto a step, so it may pick a spot one block up. Heavy blocks
     * never hop; blocks so heavy their scaled hop can't clear a block only look level or lower.
     */
    static boolean climbs(Throwables.Weight weight) {
        return CLIMBS.computeIfAbsent(weight, w -> !w.heavy() && rise(hopSpeed(true, w)) >= STEP_HEIGHT);
    }

    /** The nearest cell that would hold the block; ties are picked at random so piles spread out. */
    @Nullable
    private static BlockPos nearestPlaceable(ServerLevel level, BlockState state, BlockPos here, boolean climbs,
                                             RandomSource rng) {
        List<BlockPos> best = new ArrayList<>();
        double bestDistance = Double.MAX_VALUE;
        // A block that can't climb (heavy, or too heavy to hop onto a step) only looks level or one step down.
        for (int dy : climbs ? new int[] {0, 1, -1} : new int[] {0, -1}) {
            for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
                for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos candidate = here.offset(dx, dy, dz);
                    double distance = dx * dx + dz * dz + Math.abs(dy) * 0.5;
                    if (distance > bestDistance || !Landing.canPlace(level, state, candidate)) {
                        continue;
                    }
                    if (distance < bestDistance) {
                        best.clear();
                        bestDistance = distance;
                    }
                    best.add(candidate);
                }
            }
        }
        return Jitter.pick(best, rng);
    }
}
