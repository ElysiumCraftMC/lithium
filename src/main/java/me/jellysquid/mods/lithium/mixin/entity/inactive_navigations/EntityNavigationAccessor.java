package me.jellysquid.mods.lithium.mixin.entity.inactive_navigations;

import net.minecraft.entity.ai.pathing.EntityNavigation;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityNavigation.class)
public interface EntityNavigationAccessor {

    @Accessor("entity")
    MobEntity getMobEntity();
}
