package me.jellysquid.mods.lithium.common.entity.projectile;

import net.minecraft.entity.Entity;

import java.util.function.Predicate;

/**
 * Marks a predicate that calls {@link net.minecraft.entity.projectile.ProjectileEntity#canHit(Entity)} of the projectile
 * that is searching for entities.
 */
public record ProjectileCanHitPredicate(Predicate<Entity> canHit) implements Predicate<Entity> {
    @Override
    public boolean test(Entity entity) {
        return this.canHit.test(entity);
    }
}
