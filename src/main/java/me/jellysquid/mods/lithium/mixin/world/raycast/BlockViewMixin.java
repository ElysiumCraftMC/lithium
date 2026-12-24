package me.jellysquid.mods.lithium.mixin.world.raycast;

import me.jellysquid.mods.lithium.common.world.BlockHitFactory;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.BiFunction;
import java.util.function.Function;

@Mixin(BlockView.class)
public interface BlockViewMixin {

    /**
     * Only wraps the hit factory of the worlds of the game itself. Fake worlds of other mods might not implement chunk
     * access. The original factory handles the chunks that are not loaded, as other mods change what happens there.
     */
    @ModifyArg(
            method = "raycast(Lnet/minecraft/world/RaycastContext;)Lnet/minecraft/util/hit/BlockHitResult;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/BlockView;raycast(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Ljava/lang/Object;Ljava/util/function/BiFunction;Ljava/util/function/Function;)Ljava/lang/Object;"
            ),
            index = 3
    )
    private BiFunction<RaycastContext, BlockPos, BlockHitResult> useFasterHitFactory(Vec3d start, Vec3d end, Object context, BiFunction<RaycastContext, BlockPos, BlockHitResult> blockHitFactory, Function<RaycastContext, BlockHitResult> missFactory) {
        if (this instanceof ServerWorld || this instanceof World world && world.isClient()) {
            boolean handleFluids = ((RaycastContextAccessor) context).lithium$getFluidHandling() != RaycastContext.FluidHandling.NONE;
            return new BlockHitFactory((World) this, handleFluids, blockHitFactory);
        }
        return blockHitFactory;
    }
}
