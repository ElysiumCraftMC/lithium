package me.jellysquid.mods.lithium.mixin.ai.non_poi_block_search;

import net.minecraft.entity.ai.goal.MoveToTargetPosGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MoveToTargetPosGoal.class)
public interface MoveToTargetPosGoalAccessor {
    @Accessor("range")
    int lithium$getRange();

    @Accessor("maxYDifference")
    int lithium$getMaxYDifference();
}
