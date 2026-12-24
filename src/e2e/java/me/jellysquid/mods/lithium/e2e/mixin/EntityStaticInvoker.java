package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/**
 * Separate from {@link EntityInvoker}, because one mixin cannot map two overloads of the same method.
 */
@Mixin(Entity.class)
public interface EntityStaticInvoker {
    @Invoker("adjustMovementForCollisions")
    static Vec3d invokeAdjustMovementForCollisions(Vec3d movement, Box entityBoundingBox, List<VoxelShape> collisions) {
        throw new AssertionError();
    }
}
