package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PersistentProjectileEntity.class)
public interface PersistentProjectileEntityInvoker {
    @Invoker("getEntityCollision")
    EntityHitResult invokeGetEntityCollision(Vec3d currentPosition, Vec3d nextPosition);
}
