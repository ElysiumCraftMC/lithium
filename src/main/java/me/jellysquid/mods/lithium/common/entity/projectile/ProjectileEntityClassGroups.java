package me.jellysquid.mods.lithium.common.entity.projectile;

import me.jellysquid.mods.lithium.common.entity.EntityClassGroup;
import me.jellysquid.mods.lithium.common.reflection.ReflectionUtil;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ShulkerBulletEntity;

public class ProjectileEntityClassGroups {
    /**
     * Projectiles that can only hit entities whose {@link Entity#canHit()} returns true. Projectiles that override
     * {@link ProjectileEntity#canHit(Entity)} are excluded, unless they are known to only restrict it further.
     */
    public static final EntityClassGroup OPTIMIZED_PROJECTILES;
    /**
     * Entities that override {@link Entity#canHit()}, which returns false by default.
     */
    public static final EntityClassGroup MAYBE_HITTABLE;

    static {
        MappingResolver mappings = FabricLoader.getInstance().getMappingResolver();
        String projectileCanHit = mappings.mapMethodName("intermediary", "net.minecraft.class_1676", "method_26958", "(Lnet/minecraft/class_1297;)Z");
        String entityCanHit = mappings.mapMethodName("intermediary", "net.minecraft.class_1297", "method_5863", "()Z");

        OPTIMIZED_PROJECTILES = new EntityClassGroup(entityClass -> {
            if (!ProjectileEntity.class.isAssignableFrom(entityClass)) {
                return false;
            }
            Class<?> knownParent = ProjectileEntity.class;
            if (ExplosiveProjectileEntity.class.isAssignableFrom(entityClass)) {
                knownParent = ExplosiveProjectileEntity.class;
            } else if (PersistentProjectileEntity.class.isAssignableFrom(entityClass)) {
                knownParent = PersistentProjectileEntity.class;
            } else if (ShulkerBulletEntity.class.isAssignableFrom(entityClass)) {
                knownParent = ShulkerBulletEntity.class;
            }
            return !ReflectionUtil.hasMethodOverride(entityClass, knownParent, true, projectileCanHit, Entity.class);
        });
        MAYBE_HITTABLE = new EntityClassGroup(entityClass -> ReflectionUtil.hasMethodOverride(entityClass, Entity.class, true, entityCanHit));

        //sanity check: in case the method names changed, we fail
        if (OPTIMIZED_PROJECTILES.contains(FishingBobberEntity.class) || !OPTIMIZED_PROJECTILES.contains(ArrowEntity.class) || !MAYBE_HITTABLE.contains(LivingEntity.class)) {
            throw new AssertionError();
        }
        OPTIMIZED_PROJECTILES.clear();
        MAYBE_HITTABLE.clear();
    }
}
