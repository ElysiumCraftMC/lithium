package me.jellysquid.mods.lithium.mixin.entity.projectile_projectile_collisions;

import me.jellysquid.mods.lithium.common.entity.projectile.ProjectileCanHitPredicate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.LlamaSpitEntity;
import net.minecraft.entity.projectile.ShulkerBulletEntity;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

@Mixin({ThrownEntity.class, ExplosiveProjectileEntity.class, LlamaSpitEntity.class, FireworkRocketEntity.class, ShulkerBulletEntity.class})
public class ProjectilesMixin {

    @ModifyArg(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/projectile/ProjectileUtil;getCollision(Lnet/minecraft/entity/Entity;Ljava/util/function/Predicate;)Lnet/minecraft/util/hit/HitResult;")
    )
    private Predicate<Entity> markPredicate(Predicate<Entity> canHit) {
        return new ProjectileCanHitPredicate(canHit);
    }
}
