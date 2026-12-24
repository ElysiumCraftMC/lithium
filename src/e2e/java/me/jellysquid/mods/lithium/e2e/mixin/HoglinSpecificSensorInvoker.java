package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.entity.ai.brain.sensor.HoglinSpecificSensor;
import net.minecraft.entity.mob.HoglinEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

@Mixin(HoglinSpecificSensor.class)
public interface HoglinSpecificSensorInvoker {
    @Invoker("findNearestWarpedFungus")
    Optional<BlockPos> invokeFindNearestWarpedFungus(ServerWorld world, HoglinEntity hoglin);
}
