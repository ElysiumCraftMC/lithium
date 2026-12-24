package me.jellysquid.mods.lithium.common.entity.nearby_tracker;

import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.entity.EntityLike;
import net.minecraft.world.entity.SectionedEntityCache;
import org.jetbrains.annotations.Nullable;

public interface NearbyEntityListenerProvider {
    @Nullable
    NearbyEntityListenerMulti getListener();

    void addListener(NearbyEntityListener listener);

    /**
     * Must be called when the entity is added to, moved to another section in or removed from the entity cache.
     *
     * @param prevPos the previous section, or null when the entity is added
     * @param newPos  the new section, or null when the entity is removed
     */
    void updateListenerRegistration(SectionedEntityCache<? extends EntityLike> entityCache, @Nullable ChunkSectionPos prevPos, @Nullable ChunkSectionPos newPos);
}
