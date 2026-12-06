package xyz.pyrehaven.throwableblocks.mixin;

import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Opens vanilla's private falling-block constructor. The public FallingBlockEntity.fall() can't be
 * used: it turns the block at the spawn spot into air, which is how the old mod deleted blocks.
 */
@Mixin(FallingBlockEntity.class)
public interface FallingBlockEntityInvoker {
    @Invoker("<init>")
    static FallingBlockEntity throwableBlocks$create(Level level, double x, double y, double z, BlockState state) {
        throw new AssertionError("Mixin replaces this body");
    }

    /** The falling block's state, which vanilla places when it lands. */
    @Accessor("blockState")
    void throwableBlocks$setBlockState(BlockState state);
}
