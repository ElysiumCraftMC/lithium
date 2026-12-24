package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ProjectileEntity.class)
public interface ProjectileEntityInvoker {
    @Invoker("canHit")
    boolean invokeCanHit(Entity entity);
}
