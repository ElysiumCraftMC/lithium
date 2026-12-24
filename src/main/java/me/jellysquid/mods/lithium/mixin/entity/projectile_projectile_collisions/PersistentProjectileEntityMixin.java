package me.jellysquid.mods.lithium.mixin.entity.projectile_projectile_collisions;

import me.jellysquid.mods.lithium.common.entity.projectile.ProjectileCanHitPredicate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

@Mixin(PersistentProjectileEntity.class)
public class PersistentProjectileEntityMixin {

    @ModifyArg(
            method = "getEntityCollision",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/projectile/ProjectileUtil;getEntityCollision(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;)Lnet/minecraft/util/hit/EntityHitResult;")
    )
    private Predicate<Entity> markPredicate(Predicate<Entity> canHit) {
        return new ProjectileCanHitPredicate(canHit);
    }
}
