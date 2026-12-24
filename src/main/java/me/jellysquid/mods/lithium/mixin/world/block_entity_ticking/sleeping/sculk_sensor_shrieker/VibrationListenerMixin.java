package me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.sleeping.sculk_sensor_shrieker;

import me.jellysquid.mods.lithium.common.block.entity.SleepingBlockEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;
import net.minecraft.world.event.listener.VibrationListener;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VibrationListener.class)
public class VibrationListenerMixin {
    @Shadow
    @Final
    protected VibrationListener.Callback callback;
    @Shadow
    protected VibrationListener.Vibration vibration;

    @Inject(method = "tick", at = @At("RETURN"))
    private void sleepWithoutVibration(World world, CallbackInfo ci) {
        if (this.vibration == null && this.callback instanceof SleepingBlockEntity sleepingBlockEntity) {
            sleepingBlockEntity.startSleeping();
        }
    }

    @Inject(
            method = "listen(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/world/event/GameEvent;Lnet/minecraft/world/event/GameEvent$Emitter;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;)V",
            at = @At("RETURN")
    )
    private void wakeUpOnVibration(ServerWorld world, GameEvent gameEvent, GameEvent.Emitter emitter, Vec3d start, Vec3d end, CallbackInfo ci) {
        if (this.callback instanceof SleepingBlockEntity sleepingBlockEntity) {
            sleepingBlockEntity.wakeUpNow();
        }
    }
}
