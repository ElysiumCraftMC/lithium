package me.jellysquid.mods.lithium.mixin.world.game_events.dispatch;

import me.jellysquid.mods.lithium.common.world.game_events.GameEventListenerChunks;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.event.listener.GameEventDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldChunk.class)
public abstract class WorldChunkMixin {
    @Shadow
    @Final
    World world;

    /**
     * Dispatching events does not use this method, so it is only called for adding or removing listeners.
     */
    @Inject(method = "getGameEventDispatcher", at = @At("HEAD"))
    private void rememberChunkWithListeners(int ySectionCoord, CallbackInfoReturnable<GameEventDispatcher> cir) {
        if (this.world instanceof GameEventListenerChunks listenerChunks) {
            ChunkPos pos = ((Chunk) (Object) this).getPos();
            listenerChunks.getGameEventListenerChunks().add(pos.toLong());
        }
    }
}
