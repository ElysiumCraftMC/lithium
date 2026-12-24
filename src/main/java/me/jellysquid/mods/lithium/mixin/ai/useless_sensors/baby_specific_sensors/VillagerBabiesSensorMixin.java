package me.jellysquid.mods.lithium.mixin.ai.useless_sensors.baby_specific_sensors;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.sensor.VillagerBabiesSensor;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillagerBabiesSensor.class)
public class VillagerBabiesSensorMixin {

    /**
     * Only villager babies have the play activity, which is the only user of this memory.
     */
    @Inject(
            method = "sense(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/LivingEntity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void skipSearchOfAdults(ServerWorld world, LivingEntity entity, CallbackInfo ci) {
        if (entity instanceof VillagerEntity && !entity.isBaby()) {
            entity.getBrain().forget(MemoryModuleType.VISIBLE_VILLAGER_BABIES);
            ci.cancel();
        }
    }
}
