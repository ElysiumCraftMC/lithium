package me.jellysquid.mods.lithium.mixin.ai.non_poi_block_search;

import me.jellysquid.mods.lithium.common.ai.non_poi_block_search.SectionBlockFilter;
import net.minecraft.block.Block;
import net.minecraft.entity.ai.goal.MoveToTargetPosGoal;
import net.minecraft.entity.ai.goal.StepAndDestroyBlockGoal;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.ChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(StepAndDestroyBlockGoal.class)
public abstract class StepAndDestroyBlockGoalMixin extends MoveToTargetPosGoal {
    @Shadow
    @Final
    private Block targetBlock;

    public StepAndDestroyBlockGoalMixin(PathAwareEntity mob, double speed, int range) {
        super(mob, speed, range);
    }

    /**
     * The search is quite laggy when many zombies look for turtle eggs, as it checks more than 15000 positions.
     * The original search handles chunks that are not loaded, as it might wait for them.
     *
     * @author jcw780, 2No2Name
     * @reason Only check positions in chunk sections that contain the target block
     */
    @Redirect(
            method = "hasAvailableTarget()Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/ai/goal/StepAndDestroyBlockGoal;findTargetPos()Z")
    )
    private boolean findTargetPosFaster(StepAndDestroyBlockGoal goal) {
        MoveToTargetPosGoalAccessor accessor = (MoveToTargetPosGoalAccessor) this;
        int range = accessor.lithium$getRange();
        int maxYDifference = accessor.lithium$getMaxYDifference();
        BlockPos center = this.mob.getBlockPos().down();
        SectionBlockFilter sections = new SectionBlockFilter(this.mob.world, center, range, Math.max(maxYDifference, Math.abs(this.lowestY)), state -> state.isOf(this.targetBlock));
        if (sections.hasUnloadedChunk()) {
            return this.findTargetPos();
        }
        if (!sections.hasAnyMatch()) {
            return false;
        }

        //[VanillaCopy] MoveToTargetPosGoal#findTargetPos
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int y = this.lowestY; y <= maxYDifference; y = y > 0 ? -y : 1 - y) {
            if (!sections.mayMatchAtY(center.getY() + y)) {
                continue;
            }
            for (int ring = 0; ring < range; ring++) {
                for (int x = 0; x <= ring; x = x > 0 ? -x : 1 - x) {
                    for (int z = x < ring && x > -ring ? ring : 0; z <= ring; z = z > 0 ? -z : 1 - z) {
                        pos.set(center, x, y, z);
                        ChunkSection section = sections.getMatchingSection(pos);
                        if (section != null
                                && section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15).isOf(this.targetBlock)
                                && this.mob.isInWalkTargetRange(pos)
                                && this.isTargetPos(this.mob.world, pos)) {
                            this.targetPos = pos;
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }
}
