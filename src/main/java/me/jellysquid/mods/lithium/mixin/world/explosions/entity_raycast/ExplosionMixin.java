package me.jellysquid.mods.lithium.mixin.world.explosions.entity_raycast;

import me.jellysquid.mods.lithium.common.explosion.ExplosionExposureCalculator;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Explosion.class)
public class ExplosionMixin {

    @Inject(
            method = "getExposure(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/entity/Entity;)F",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void calculateExposureFaster(Vec3d source, Entity entity, CallbackInfoReturnable<Float> cir) {
        float exposure = ExplosionExposureCalculator.getExposure(source, entity);
        if (exposure != ExplosionExposureCalculator.CHUNK_NOT_LOADED) {
            cir.setReturnValue(exposure);
        }
    }
}
