package me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.chunk_tickable;

import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class WorldMixin {
    @Shadow
    private boolean iteratingTickingBlockEntities;

    /**
     * The chunk of the previous block entity, if it is ticking. Block entities of the same chunk are usually next to
     * each other in the ticking list.
     */
    private long lastTickableChunk = ChunkPos.MARKER;

    @Inject(method = "tickBlockEntities", at = @At("HEAD"))
    private void resetLastTickableChunk(CallbackInfo ci) {
        this.lastTickableChunk = ChunkPos.MARKER;
    }

    @Redirect(
            method = "shouldTickBlockPos",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;shouldTickBlocksInChunk(J)Z")
    )
    private boolean shouldTickBlocksInCachedChunk(World world, long chunkPos) {
        if (!this.iteratingTickingBlockEntities) {
            return world.shouldTickBlocksInChunk(chunkPos);
        }
        if (chunkPos == this.lastTickableChunk) {
            return true;
        }
        boolean isTickable = world.shouldTickBlocksInChunk(chunkPos);
        if (isTickable) {
            this.lastTickableChunk = chunkPos;
        }
        return isTickable;
    }
}
