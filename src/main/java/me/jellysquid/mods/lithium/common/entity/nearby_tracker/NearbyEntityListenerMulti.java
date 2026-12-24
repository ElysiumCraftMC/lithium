package me.jellysquid.mods.lithium.common.entity.nearby_tracker;

import me.jellysquid.mods.lithium.common.util.tuples.Range6Int;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.entity.EntityLike;
import net.minecraft.world.entity.SectionedEntityCache;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Allows for multiple listeners on an entity to be grouped under one logical listener. No guarantees are made about the
 * order of which each sub-listener will be notified.
 */
public class NearbyEntityListenerMulti implements NearbyEntityListener {
    private final List<NearbyEntityListener> listeners = new ArrayList<>(4);
    private Range6Int range = null;

    //The registration state, null when not registered to any entity sections
    private SectionedEntityCache<? extends EntityLike> entityCache;
    private ChunkSectionPos centerPos;

    /**
     * Can be called after the entity was added to the world, e.g. when mods add AI goals later.
     */
    public void addListener(NearbyEntityListener listener) {
        this.changeListeners(() -> this.listeners.add(listener));
    }

    public void removeListener(NearbyEntityListener listener) {
        this.changeListeners(() -> this.listeners.remove(listener));
    }

    private void changeListeners(Runnable change) {
        SectionedEntityCache<? extends EntityLike> entityCache = this.entityCache;
        ChunkSectionPos centerPos = this.centerPos;

        //Register again, as the range might change, and added listeners must be notified about the entities already in range
        if (centerPos != null) {
            this.forEachChunkInRangeChange(entityCache, centerPos, null);
        }
        change.run();
        this.range = null;
        if (centerPos != null) {
            this.forEachChunkInRangeChange(entityCache, null, centerPos);
        }
    }

    @Override
    public void forEachChunkInRangeChange(SectionedEntityCache<? extends EntityLike> entityCache, @Nullable ChunkSectionPos prevCenterPos, @Nullable ChunkSectionPos newCenterPos) {
        NearbyEntityListener.super.forEachChunkInRangeChange(entityCache, prevCenterPos, newCenterPos);
        this.entityCache = newCenterPos == null ? null : entityCache;
        this.centerPos = newCenterPos;
    }

    @Override
    public Range6Int getChunkRange() {
        if (this.range != null) {
            return this.range;
        }
        return this.calculateRange();
    }
    private Range6Int calculateRange() {
        if (this.listeners.isEmpty()) {
            return this.range = EMPTY_RANGE;
        }
        int positiveX = -1;
        int positiveY = -1;
        int positiveZ = -1;
        int negativeX = 0;
        int negativeY = 0;
        int negativeZ = 0;

        for (NearbyEntityListener listener : this.listeners) {
            Range6Int chunkRange = listener.getChunkRange();
            positiveX = Math.max(chunkRange.positiveX(), positiveX);
            positiveY = Math.max(chunkRange.positiveY(), positiveY);
            positiveZ = Math.max(chunkRange.positiveZ(), positiveZ);
            negativeX = Math.max(chunkRange.negativeX(), negativeX);
            negativeY = Math.max(chunkRange.negativeY(), negativeY);
            negativeZ = Math.max(chunkRange.negativeZ(), negativeZ);

        }
        return this.range = new Range6Int(positiveX, positiveY, positiveZ, negativeX, negativeY, negativeZ);
    }

    @Override
    public void onEntityEnteredRange(Entity entity) {
        for (NearbyEntityListener listener : this.listeners) {
            listener.onEntityEnteredRange(entity);
        }
    }

    @Override
    public void onEntityLeftRange(Entity entity) {
        for (NearbyEntityListener listener : this.listeners) {
            listener.onEntityLeftRange(entity);
        }
    }

    @Override
    public String toString() {
        StringBuilder sublisteners = new StringBuilder();
        String comma = "";
        for (NearbyEntityListener listener : this.listeners) {
            sublisteners.append(comma).append(listener.toString());
            comma = ","; //trick to drop the first comma
        }

        return super.toString() + " with sublisteners: [" + sublisteners + "]";
    }
}
