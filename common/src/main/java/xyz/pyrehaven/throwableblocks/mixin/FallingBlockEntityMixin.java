package xyz.pyrehaven.throwableblocks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.pyrehaven.throwableblocks.Bounce;
import xyz.pyrehaven.throwableblocks.Flight;
import xyz.pyrehaven.throwableblocks.Landing;
import xyz.pyrehaven.throwableblocks.Orient;
import xyz.pyrehaven.throwableblocks.ThrowDisplay;
import xyz.pyrehaven.throwableblocks.ThrowLight;
import xyz.pyrehaven.throwableblocks.ThrownEntity;
import xyz.pyrehaven.throwableblocks.ThrownState;

/**
 * Carries a thrown falling block's {@link ThrownState} and hands moments of vanilla's tick to
 * Throwable Blocks: before it moves (Flight: hitting someone), right after it moves (Bounce: honey,
 * slime, walls, floor; then Orient keeps the block turned to its flight), vanilla's "has it
 * landed?" check (Landing), vanilla's placement check (Landing: the thrower's permission), the end
 * of the tick (ThrowLight: the moving light; ThrowDisplay: the display), its spawn packet (air
 * while a display draws it) and its removal (light and display go too). Falling blocks that weren't
 * thrown are untouched.
 */
@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin extends Entity implements ThrownEntity {
    @Shadow
    private boolean cancelDrop;

    @Unique
    @Nullable
    private ThrownState throwableBlocks$state;

    private FallingBlockEntityMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public ThrownState throwableBlocks$thrown() {
        return throwableBlocks$state;
    }

    @Override
    public void throwableBlocks$setThrown(ThrownState state) {
        throwableBlocks$state = state;
    }

    /** Any removal (landing, kill, timeout, unload): its light and display go with it (the display at the end of the tick). */
    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        if (throwableBlocks$state != null) {
            ThrowLight.release(throwableBlocks$state);
            ThrowDisplay.release(throwableBlocks$state);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void throwableBlocks$beforeTick(CallbackInfo info) {
        if (throwableBlocks$state != null) {
            Flight.beforeTick(this, this);
        }
    }

    /** RETURN (not TAIL) so the light also follows on vanilla's early returns, e.g. right after landing. */
    @Inject(method = "tick", at = @At("RETURN"))
    private void throwableBlocks$afterTick(CallbackInfo info) {
        if (throwableBlocks$state != null) {
            ThrowLight.follow(this, throwableBlocks$state);
            ThrowDisplay.follow(this, throwableBlocks$state);
        }
    }

    /**
     * A thrown block drawn by a display tells clients it is air, so they draw nothing for it. A
     * client discards a falling block of air on its own first tick (vanilla's tick starts with that
     * check, on both sides), so only the server keeps the real one; the movement updates it still
     * sends for it are ignored by clients, which no longer know that entity.
     */
    @WrapOperation(method = "getAddEntityPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;getId(Lnet/minecraft/world/level/block/state/BlockState;)I"))
    private int throwableBlocks$shownStateId(BlockState state, Operation<Integer> getId) {
        boolean hidden = throwableBlocks$state != null && ThrowDisplay.shown(throwableBlocks$state);
        return getId.call(hidden ? Blocks.AIR.defaultBlockState() : state);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void throwableBlocks$afterMove(FallingBlockEntity self, MoverType type, Vec3 motion, Operation<Void> move) {
        move.call(self, type, motion);
        if (throwableBlocks$state != null) {
            Bounce.afterMove(self, motion);
            if (!self.isRemoved()) {
                Orient.keepTurned(self, throwableBlocks$state);
            }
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
        return survives && (throwableBlocks$state == null
                || Landing.vanillaMayPlace((FallingBlockEntity) (Object) this, throwableBlocks$state, pos));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;onGround()Z"))
    private boolean throwableBlocks$landed(FallingBlockEntity self, Operation<Boolean> onGround) {
        boolean vanilla = onGround.call(self);
        return throwableBlocks$state == null ? vanilla : Landing.readyToLand(self, vanilla, cancelDrop);
    }
}
