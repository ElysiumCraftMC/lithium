package me.jellysquid.mods.lithium.mixin.ai.task.run.long_jump_weighted_choice;

import me.jellysquid.mods.lithium.common.ai.LongJumpChoiceList;
import net.minecraft.entity.ai.brain.task.LongJumpTask;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

@Mixin(LongJumpTask.class)
public class LongJumpTaskMixin<E extends MobEntity> {
    @Shadow
    protected List<LongJumpTask.Target> targets;

    @Shadow
    @Final
    protected int horizontalRange;

    @Shadow
    @Final
    protected int verticalRange;

    /**
     * Collecting the targets is the last thing the method does.
     */
    @Inject(
            method = "run(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/mob/MobEntity;J)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/BlockPos;stream(IIIIII)Ljava/util/stream/Stream;"),
            cancellable = true
    )
    private void collectTargetsFaster(ServerWorld world, E entity, long time, CallbackInfo ci) {
        if (this.horizontalRange >= 0 && this.verticalRange >= 0 && this.horizontalRange <= LongJumpChoiceList.MAX_RANGE && this.verticalRange <= LongJumpChoiceList.MAX_RANGE) {
            this.targets = LongJumpChoiceList.forCenter(entity.getBlockPos(), this.horizontalRange, this.verticalRange);
            ci.cancel();
        }
    }

    @Inject(
            method = "getTarget(Lnet/minecraft/server/world/ServerWorld;)Ljava/util/Optional;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void removeRandomTargetFaster(ServerWorld world, CallbackInfoReturnable<Optional<LongJumpTask.Target>> cir) {
        if (this.targets instanceof LongJumpChoiceList choiceList) {
            cir.setReturnValue(Optional.ofNullable(choiceList.removeRandom(world.random)));
        }
    }
}
