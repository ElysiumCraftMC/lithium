package me.jellysquid.mods.lithium.mixin.entity.sprinting_particles;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
public class EntityMixin {

    @Redirect(
            method = "baseTick()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;shouldSpawnSprintingParticles()Z")
    )
    private boolean skipParticlesOnServer(Entity entity) {
        return entity.world.isClient() && entity.shouldSpawnSprintingParticles();
    }
}
