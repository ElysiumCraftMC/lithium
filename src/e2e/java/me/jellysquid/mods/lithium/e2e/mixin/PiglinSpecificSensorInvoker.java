package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.sensor.PiglinSpecificSensor;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

@Mixin(PiglinSpecificSensor.class)
public interface PiglinSpecificSensorInvoker {
    @Invoker("findPiglinRepellent")
    static Optional<BlockPos> invokeFindPiglinRepellent(ServerWorld world, LivingEntity entity) {
        throw new AssertionError();
    }
}
