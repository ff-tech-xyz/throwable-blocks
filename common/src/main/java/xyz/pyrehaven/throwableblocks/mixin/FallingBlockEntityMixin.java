package xyz.pyrehaven.throwableblocks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.Flight;
import xyz.pyrehaven.throwableblocks.Landing;
import xyz.pyrehaven.throwableblocks.Settle;
import xyz.pyrehaven.throwableblocks.ThrowDisplay;
import xyz.pyrehaven.throwableblocks.ThrowLight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;
import xyz.pyrehaven.throwableblocks.ThrownState;

/**
 * For thrown falling blocks only (ThrownState lives in EntityThrownMixin), hands three moments of
 * vanilla's tick to Throwable Blocks: before it moves (Flight: hitting someone), right after it
 * moves (Settle: bounce, slide, honey), and vanilla's "has it landed?" check (Settle: only once it
 * can be placed), plus the end of the tick (ThrowLight: the moving light; ThrowDisplay: the display
 * drawing a thrown block with a per-column offset) and its spawn packet (air while a display draws it).
 * Normal falling blocks are untouched.
 */
@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin {
    @Shadow
    private boolean cancelDrop;

    @Unique
    private ThrownState throwableBlocks$state() {
        return ((ThrownEntity) this).throwableBlocks$thrown();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void throwableBlocks$beforeTick(CallbackInfo info) {
        if (throwableBlocks$state() != null) {
            Flight.beforeTick((Entity) (Object) this, (ThrownEntity) this);
        }
    }

    /** RETURN (not TAIL) so the light also follows on vanilla's early returns, e.g. right after landing. */
    @Inject(method = "tick", at = @At("RETURN"))
    private void throwableBlocks$afterTick(CallbackInfo info) {
        ThrownState state = throwableBlocks$state();
        if (state != null) {
            ThrowLight.follow((Entity) (Object) this, state);
            ThrowDisplay.follow((Entity) (Object) this, state);
        }
    }

    /**
     * A thrown block drawn by a display tells clients it is air, so they draw nothing for it.
     * The packet itself still goes out, so the entity is still tracked as normal.
     */
    @WrapOperation(method = "getAddEntityPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;getId(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private int throwableBlocks$shownStateId(BlockState state, Operation<Integer> getId) {
        ThrownState thrown = throwableBlocks$state();
        return ThrowDisplay.packetStateId(thrown != null && ThrowDisplay.shown(thrown),
                getId.call(state), getId.call(Blocks.AIR.defaultBlockState()));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void throwableBlocks$afterMove(FallingBlockEntity self, MoverType type, Vec3 motion, Operation<Void> move) {
        move.call(self, type, motion);
        if (throwableBlocks$state() != null) {
            Settle.afterMove(self, motion);
        }
    }

    /**
     * Vanilla's one placement check for a landed falling block (the same call on every supported
     * version; the placing call itself differs). A thrown block also needs its thrower's permission
     * there; without it vanilla's own "can't land" branch removes it and drops its item.
     */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;canSurvive(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean throwableBlocks$mayPlace(BlockState state, LevelReader level, BlockPos pos, Operation<Boolean> canSurvive) {
        boolean survives = canSurvive.call(state, level, pos);
        ThrownState thrown = throwableBlocks$state();
        return survives && (thrown == null || Landing.vanillaMayPlace((FallingBlockEntity) (Object) this, thrown, pos));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;onGround()Z"))
    private boolean throwableBlocks$landed(FallingBlockEntity self, Operation<Boolean> onGround) {
        boolean vanilla = onGround.call(self);
        return throwableBlocks$state() == null ? vanilla : Settle.readyToLand(self, vanilla, cancelDrop);
    }
}
