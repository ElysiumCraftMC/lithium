package me.jellysquid.mods.lithium.mixin.ai.non_poi_block_search;

import me.jellysquid.mods.lithium.common.ai.non_poi_block_search.SectionBlockFilter;
import net.minecraft.entity.ai.brain.sensor.HoglinSpecificSensor;
import net.minecraft.entity.mob.HoglinEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(HoglinSpecificSensor.class)
public class HoglinSpecificSensorMixin {

    @Inject(
            method = "findNearestWarpedFungus",
            at = @At("HEAD"),
            cancellable = true
    )
    private void skipSearchWithoutRepellents(ServerWorld world, HoglinEntity hoglin, CallbackInfoReturnable<Optional<BlockPos>> cir) {
        SectionBlockFilter sections = new SectionBlockFilter(world, hoglin.getBlockPos(), 8, 4, state -> state.isIn(BlockTags.HOGLIN_REPELLENTS));
        // The vanilla search loads chunks
        if (!sections.hasAnyMatch() && !sections.hasUnloadedChunk()) {
            cir.setReturnValue(Optional.empty());
        }
    }
}
