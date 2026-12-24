package me.jellysquid.mods.lithium.mixin.ai.useless_behaviors.nitwit_job_search;

import net.minecraft.entity.ai.brain.task.FindPointOfInterestTask;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.registry.RegistryEntry;
import net.minecraft.world.poi.PointOfInterestType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/**
 * @author jcw780
 */
@Mixin(FindPointOfInterestTask.class)
public class FindPointOfInterestTaskMixin {
    @Shadow
    @Final
    private Predicate<RegistryEntry<PointOfInterestType>> poiTypePredicate;

    @Inject(
            method = "shouldRun(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/mob/PathAwareEntity;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void skipUnsuccessfulSearch(ServerWorld world, PathAwareEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (this.poiTypePredicate == PointOfInterestType.NONE) {
            cir.setReturnValue(false);
        }
    }
}
