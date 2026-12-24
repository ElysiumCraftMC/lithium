package me.jellysquid.mods.lithium.mixin.util.block_tracking;

import me.jellysquid.mods.lithium.common.block.BlockStateFlags;
import net.minecraft.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Blocks.class)
public class BlocksMixin {

    /**
     * This is called after the block and fluid tags were (re)loaded, and it updates the flags of all block states.
     * Existing block counts are based on the previous flags.
     */
    @Inject(method = "refreshShapeCache()V", at = @At("RETURN"))
    private static void invalidateBlockCounts(CallbackInfo ci) {
        BlockStateFlags.invalidateBlockCounts();
    }
}
