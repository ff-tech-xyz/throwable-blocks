package xyz.pyrehaven.throwableblocks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a thrown block does each tick before vanilla moves it: when a mob or player is in its path
 * it stops dead and drops onto them (once), and TNT goes off when it touches anything (unless the
 * config turned impact off). With the fuse disabled, thrown TNT's fuse is held in flight, and TNT
 * that never touches anything drops as an item after {@link Settle#FLIGHT_LIMIT}. Damage, landing,
 * placing the block, breaking into an item and the explosion are all vanilla's own code.
 */
public final class Flight {
    /** The thrower can't hit themselves for this many ticks, so a block can't clip them on the way out. */
    private static final int OWNER_GRACE_TICKS = 5;
    /** Extra reach around the block when checking for hits, same idea as vanilla projectiles. */
    private static final float HIT_MARGIN = 0.3F;

    private Flight() {}

    /**
     * Called by the TNT mixin at the start of a thrown primed TNT's tick. True if it has been
     * removed (timed out and dropped as an item), so vanilla's tick must not run.
     */
    public static boolean beforeTntTick(PrimedTnt tnt, ThrownEntity handle) {
        ThrownState state = handle.throwableBlocks$thrown();
        if (state == null || !(tnt.level() instanceof ServerLevel level)) {
            return false;
        }
        Thrower.TntMode mode = state.tntMode();
        if (mode == null) {
            mode = Thrower.TntMode.FUSE_AND_IMPACT;
        }
        if (dropsAsItem(mode, tnt.tickCount)) {
            ItemEntity item = new ItemEntity(level, tnt.getX(), tnt.getY(), tnt.getZ(), new ItemStack(Items.TNT));
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
            tnt.discard();
            return true;
        }
        // Before Flight, so an impact's fuse 0 this tick is not overwritten.
        int fuse = heldFuse(mode, tnt.getFuse());
        if (fuse != tnt.getFuse()) {
            tnt.setFuse(fuse);
        }
        if (mode.explodesOnImpact()) {
            beforeTick(tnt, handle);
        }
        return false;
    }

    /**
     * The fuse to start this tick with: back at the full {@link Thrower#TNT_FUSE_TICKS} while it is
     * held (vanilla then counts it down one, and the next tick puts it back), so it never runs out;
     * otherwise left to count down. A fuse already at 0 (impact) is never put back.
     */
    static int heldFuse(Thrower.TntMode mode, int fuse) {
        return mode.fuseHeld() && fuse > 0 ? Thrower.TNT_FUSE_TICKS : fuse;
    }

    /**
     * Held-fuse TNT that has flown {@link Settle#FLIGHT_LIMIT} ticks without touching anything (the
     * void) is removed and drops one TNT item, no explosion. Fused TNT always explodes in time.
     */
    static boolean dropsAsItem(Thrower.TntMode mode, int tickCount) {
        return mode.fuseHeld() && tickCount >= Settle.FLIGHT_LIMIT;
    }

    /** Called by the mixins at the start of a thrown falling block's or TNT's tick. */
    public static void beforeTick(Entity entity, ThrownEntity handle) {
        ThrownState state = handle.throwableBlocks$thrown();
        if (state == null || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (!state.hit()) {
            EntityHitResult hit = findHit(level, entity, state);
            if (hit != null) {
                dropOnTarget(entity);
                state.markHit();
            }
        }
        if (entity instanceof PrimedTnt tnt && touched(tnt, state)) {
            // Fuse 0 makes vanilla's own tick explode it right now, owner and all.
            tnt.setFuse(0);
        }
    }

    private static EntityHitResult findHit(ServerLevel level, Entity entity, ThrownState state) {
        Vec3 from = entity.position();
        Vec3 motion = entity.getDeltaMovement();
        return ProjectileUtil.getEntityHitResult(level, entity, from, from.add(motion),
                entity.getBoundingBox().expandTowards(motion).inflate(1.0),
                target -> canHit(entity, state, target), HIT_MARGIN);
    }

    private static boolean canHit(Entity thrown, ThrownState state, Entity target) {
        if (!(target instanceof LivingEntity) || !target.isAlive() || target.isSpectator()) {
            return false;
        }
        return !target.getUUID().equals(state.owner()) || thrown.tickCount > OWNER_GRACE_TICKS;
    }

    /**
     * Stops the block's sideways (and upward) motion so it falls straight onto whoever it hit.
     * Vanilla's landing code then hurts them with the normal falling-block damage.
     */
    private static void dropOnTarget(Entity thrown) {
        Vec3 motion = thrown.getDeltaMovement();
        // push() also tells watching players about the new motion.
        thrown.push(-motion.x, motion.y > 0 ? -motion.y : 0, -motion.z);
    }

    private static boolean touched(PrimedTnt tnt, ThrownState state) {
        return state.hit() || tnt.onGround() || tnt.horizontalCollision || tnt.verticalCollision;
    }
}
