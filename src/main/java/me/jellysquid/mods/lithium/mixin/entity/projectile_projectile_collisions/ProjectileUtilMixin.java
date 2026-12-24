package me.jellysquid.mods.lithium.mixin.entity.projectile_projectile_collisions;

import me.jellysquid.mods.lithium.common.entity.projectile.ProjectileCanHitPredicate;
import me.jellysquid.mods.lithium.common.entity.projectile.ProjectileEntityClassGroups;
import me.jellysquid.mods.lithium.common.world.WorldHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.entity.SectionedEntityCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Predicate;

@Mixin(ProjectileUtil.class)
public class ProjectileUtilMixin {

    @Redirect(
            method = "getEntityCollision(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;F)Lnet/minecraft/util/hit/EntityHitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getOtherEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;)Ljava/util/List;")
    )
    private static List<Entity> getHittableEntities(World world, Entity projectile, Box box, Predicate<? super Entity> predicate) {
        if (predicate instanceof ProjectileCanHitPredicate && ProjectileEntityClassGroups.OPTIMIZED_PROJECTILES.contains(projectile.getClass())) {
            SectionedEntityCache<Entity> cache = WorldHelper.getEntityCacheOrNull(world);
            if (cache != null) {
                world.getProfiler().visit("getEntities");
                return WorldHelper.getEntitiesOfClassGroupAndDragonParts(cache, projectile, ProjectileEntityClassGroups.MAYBE_HITTABLE, box, predicate);
            }
        }
        return world.getOtherEntities(projectile, box, predicate);
    }
}
