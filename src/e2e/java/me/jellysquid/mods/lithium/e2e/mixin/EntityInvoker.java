package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityInvoker {
    @Invoker("adjustMovementForCollisions")
    Vec3d invokeAdjustMovementForCollisions(Vec3d movement);
}
