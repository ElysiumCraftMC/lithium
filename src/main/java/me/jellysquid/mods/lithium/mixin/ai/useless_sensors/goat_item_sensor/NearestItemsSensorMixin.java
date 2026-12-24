package me.jellysquid.mods.lithium.mixin.ai.useless_sensors.goat_item_sensor;

import net.minecraft.entity.ai.brain.sensor.NearestItemsSensor;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.GoatEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NearestItemsSensor.class)
public class NearestItemsSensorMixin {

    @Inject(
            method = "sense(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/mob/MobEntity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void skipItemSearchOfGoats(ServerWorld world, MobEntity entity, CallbackInfo ci) {
        // Subclasses added by mods might use the result
        if (entity.getClass() == GoatEntity.class) {
            ci.cancel();
        }
    }
}
