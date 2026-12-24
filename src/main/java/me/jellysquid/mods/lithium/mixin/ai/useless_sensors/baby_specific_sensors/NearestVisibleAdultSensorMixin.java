package me.jellysquid.mods.lithium.mixin.ai.useless_sensors.baby_specific_sensors;

import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.sensor.NearestVisibleAdultSensor;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NearestVisibleAdultSensor.class)
public class NearestVisibleAdultSensorMixin {

    /**
     * The sensor itself keeps ticking, so the results of an entity that turns into a baby are updated like in vanilla.
     */
    @Inject(
            method = "sense(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/passive/PassiveEntity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void skipSearchOfAdults(ServerWorld world, PassiveEntity entity, CallbackInfo ci) {
        if (!entity.isBaby()) {
            entity.getBrain().forget(MemoryModuleType.NEAREST_VISIBLE_ADULT);
            ci.cancel();
        }
    }
}
