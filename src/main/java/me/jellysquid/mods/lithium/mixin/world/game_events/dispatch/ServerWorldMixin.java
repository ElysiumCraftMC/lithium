package me.jellysquid.mods.lithium.mixin.world.game_events.dispatch;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import me.jellysquid.mods.lithium.common.world.game_events.GameEventListenerChunks;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.event.GameEvent;
import net.minecraft.world.event.listener.GameEventDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerWorld.class)
public class ServerWorldMixin implements GameEventListenerChunks {
    private final LongOpenHashSet gameEventListenerChunks = new LongOpenHashSet();

    @Override
    public LongOpenHashSet getGameEventListenerChunks() {
        return this.gameEventListenerChunks;
    }

    @Inject(method = "unloadEntities", at = @At("RETURN"))
    private void forgetUnloadedChunk(WorldChunk chunk, CallbackInfo ci) {
        this.gameEventListenerChunks.remove(chunk.getPos().toLong());
    }

    @Inject(
            method = "emitGameEvent(Lnet/minecraft/world/event/GameEvent;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/world/event/GameEvent$Emitter;)V",
            at = @At("HEAD"), cancellable = true
    )
    private void skipWithoutListeners(GameEvent event, Vec3d emitterPos, GameEvent.Emitter emitter, CallbackInfo ci) {
        if (this.gameEventListenerChunks.isEmpty()) {
            ci.cancel();
        }
    }

    @Redirect(
            method = "emitGameEvent(Lnet/minecraft/world/event/GameEvent;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/world/event/GameEvent$Emitter;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/world/ServerChunkManager;getWorldChunk(II)Lnet/minecraft/world/chunk/WorldChunk;")
    )
    private WorldChunk getChunkWithListeners(ServerChunkManager chunkManager, int chunkX, int chunkZ) {
        return this.gameEventListenerChunks.contains(ChunkPos.toLong(chunkX, chunkZ)) ? chunkManager.getWorldChunk(chunkX, chunkZ) : null;
    }

    @Redirect(
            method = "emitGameEvent(Lnet/minecraft/world/event/GameEvent;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/world/event/GameEvent$Emitter;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/chunk/Chunk;getGameEventDispatcher(I)Lnet/minecraft/world/event/listener/GameEventDispatcher;")
    )
    private GameEventDispatcher getExistingDispatcher(Chunk chunk, int ySectionCoord) {
        GameEventDispatcher dispatcher = ((WorldChunkAccessor) chunk).getGameEventDispatchers().get(ySectionCoord);
        return dispatcher == null ? GameEventDispatcher.EMPTY : dispatcher;
    }
}
