package xyz.pyrehaven.throwableblocks.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Opens the display setters ThrowDisplay needs; vanilla only sets them from saved data. */
@Mixin(Display.class)
public interface DisplayInvoker {
    @Invoker("setTransformation")
    void throwableBlocks$setTransformation(Transformation transformation);

    /** The display's teleport_duration: ticks the client takes to glide to a new position. */
    @Invoker("setPosRotInterpolationDuration")
    void throwableBlocks$setPosRotInterpolationDuration(int ticks);
}
