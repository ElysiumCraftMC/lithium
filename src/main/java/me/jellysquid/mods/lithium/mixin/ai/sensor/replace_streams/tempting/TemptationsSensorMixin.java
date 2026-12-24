package me.jellysquid.mods.lithium.mixin.ai.sensor.replace_streams.tempting;

import net.minecraft.entity.ai.TargetPredicate;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.sensor.TemptationsSensor;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(TemptationsSensor.class)
public abstract class TemptationsSensorMixin {
    @Shadow
    @Final
    private static TargetPredicate TEMPTER_PREDICATE;

    @Shadow
    protected abstract boolean test(PlayerEntity player);

    /**
     * @author 2No2Name
     * @reason Replace Stream code
     */
    @Overwrite
    public void sense(ServerWorld world, PathAwareEntity entity) {
        ServerPlayerEntity closestPlayer = null;
        double closestDistance = Double.POSITIVE_INFINITY;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!player.isSpectator() && TEMPTER_PREDICATE.test(entity, player) && entity.isInRange(player, 10.0) && this.test(player)) {
                double distance = entity.squaredDistanceTo(player);
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closestPlayer = player;
                }
            }
        }

        Brain<?> brain = entity.getBrain();
        if (closestPlayer != null) {
            brain.remember(MemoryModuleType.TEMPTING_PLAYER, closestPlayer);
        } else {
            brain.forget(MemoryModuleType.TEMPTING_PLAYER);
        }
    }
}
