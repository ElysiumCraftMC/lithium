package me.jellysquid.mods.lithium.mixin.block_pattern_matching;

import me.jellysquid.mods.lithium.common.world.block_pattern_matching.BlockPatternExtended;
import me.jellysquid.mods.lithium.common.world.block_pattern_matching.BlockSearch;
import net.minecraft.block.Block;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockPattern.class)
public class BlockPatternMixin implements BlockPatternExtended {
    @Shadow
    @Final
    private int depth;
    @Shadow
    @Final
    private int height;
    @Shadow
    @Final
    private int width;

    private Block requiredBlock;
    private int requiredBlockCount;

    @Inject(method = "searchAround", at = @At("HEAD"), cancellable = true)
    private void countRequiredBlocksBeforeExpensiveSearch(WorldView world, BlockPos pos, CallbackInfoReturnable<BlockPattern.Result> cir) {
        if (this.requiredBlock != null) {
            // The search starts at positions up to maxOffset above pos, and the pattern extends in all directions from there
            int maxOffset = Math.max(Math.max(this.width, this.height), this.depth) - 1;
            BlockPos min = pos.add(-maxOffset, -maxOffset, -maxOffset);
            BlockPos max = pos.add(2 * maxOffset, 2 * maxOffset, 2 * maxOffset);
            if (!BlockSearch.hasAtLeast(world, min, max, this.requiredBlock, this.requiredBlockCount)) {
                cir.setReturnValue(null);
            }
        }
    }

    @Override
    public void setRequiredBlock(Block block, int count) {
        this.requiredBlock = block;
        this.requiredBlockCount = count;
    }
}
