package me.jellysquid.mods.lithium.mixin.world.chunk_access;

import com.mojang.datafixers.util.Either;
import me.jellysquid.mods.lithium.common.world.chunk.ChunkHolderExtended;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReferenceArray;

@Mixin(ChunkHolder.class)
public class ChunkHolderMixin implements ChunkHolderExtended {
    @Shadow
    @Final
    private AtomicReferenceArray<CompletableFuture<Either<Chunk, ChunkHolder.Unloaded>>> futuresByStatus;

    @Unique
    private long lastRequestTime;
    @Unique
    private int lastRequestLevel = Integer.MAX_VALUE;

    @Override
    public CompletableFuture<Either<Chunk, ChunkHolder.Unloaded>> getFutureByStatus(int index) {
        return this.futuresByStatus.get(index);
    }

    @Override
    public void setFutureForStatus(int index, CompletableFuture<Either<Chunk, ChunkHolder.Unloaded>> future) {
        this.futuresByStatus.set(index, future);
    }

    @Override
    public boolean updateLastAccessTime(long time, int level) {
        if (this.lastRequestTime == time && this.lastRequestLevel <= level) {
            return false;
        }

        this.lastRequestTime = time;
        this.lastRequestLevel = level;
        return true;
    }
}
