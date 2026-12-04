package xyz.pyrehaven.throwableblocks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a thrown block does each tick before vanilla moves it: hit a mob or player in its path
 * (once), and for TNT, go off when it touches anything. Landing, placing the block, breaking
 * into an item and the explosion itself are all left to vanilla.
 */
public final class Flight {
    /** The thrower can't hit themselves for this many ticks, so a block can't clip them on the way out. */
    private static final int OWNER_GRACE_TICKS = 5;
    /** Extra reach around the block when checking for hits, same idea as vanilla projectiles. */
    private static final float HIT_MARGIN = 0.3F;

    private Flight() {}

    /** Called by the mixins at the start of a thrown falling block's or TNT's tick. */
    public static void beforeTick(Entity entity, ThrownEntity handle) {
        ThrownState state = handle.throwableBlocks$thrown();
        if (state == null || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (!state.hit()) {
            EntityHitResult hit = findHit(level, entity, state);
            if (hit != null) {
                strike(level, entity, state, hit.getEntity());
                state = state.afterHit();
                handle.throwableBlocks$setThrown(state);
            }
        }
        if (entity instanceof PrimedTnt tnt && Config.current().tnt().explodeOnImpact() && touched(tnt, state)) {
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

    /** Hurts the target and stops the block's sideways motion, so it drops where it hit. */
    private static void strike(ServerLevel level, Entity thrown, ThrownState state, Entity target) {
        if (state.damage() > 0) {
            DamageSource source = level.damageSources().thrown(thrown, level.getEntity(state.owner()));
            target.hurtServer(level, source, state.damage());
        }
        Vec3 motion = thrown.getDeltaMovement();
        // push() also tells watching players about the new motion.
        thrown.push(-motion.x, motion.y > 0 ? -motion.y : 0, -motion.z);
    }

    private static boolean touched(PrimedTnt tnt, ThrownState state) {
        return state.hit() || tnt.onGround() || tnt.horizontalCollision || tnt.verticalCollision;
    }
}
