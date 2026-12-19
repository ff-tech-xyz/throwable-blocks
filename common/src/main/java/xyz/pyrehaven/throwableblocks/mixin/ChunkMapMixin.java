package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xyz.pyrehaven.throwableblocks.ThrowLight;

/**
 * Every chunk write (autosave, unload, the regular background saves) goes through this one method,
 * which copies the chunk on the server thread. Our moving lights are taken out of the chunk first,
 * so none is ever on disk, even if the server crashes later with a block still in flight.
 */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"))
    private void throwableBlocks$noLightsOnDisk(ChunkAccess chunk, CallbackInfoReturnable<Boolean> info) {
        ThrowLight.releaseChunk(level, chunk);
    }
}
