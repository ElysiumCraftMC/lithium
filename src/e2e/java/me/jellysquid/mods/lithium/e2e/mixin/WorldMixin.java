package me.jellysquid.mods.lithium.e2e.mixin;

import me.jellysquid.mods.lithium.e2e.ComparatorUpdateRecorder;
import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public class WorldMixin {
    @Inject(method = "updateComparators(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/Block;)V", at = @At("HEAD"))
    private void recordComparatorUpdate(BlockPos pos, Block block, CallbackInfo ci) {
        ComparatorUpdateRecorder.onUpdate((World) (Object) this, pos);
    }
}
