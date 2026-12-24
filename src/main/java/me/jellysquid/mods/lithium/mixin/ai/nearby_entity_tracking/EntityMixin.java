package me.jellysquid.mods.lithium.mixin.ai.nearby_entity_tracking;

import me.jellysquid.mods.lithium.common.entity.nearby_tracker.NearbyEntityListener;
import me.jellysquid.mods.lithium.common.entity.nearby_tracker.NearbyEntityListenerMulti;
import me.jellysquid.mods.lithium.common.entity.nearby_tracker.NearbyEntityListenerProvider;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.entity.EntityLike;
import net.minecraft.world.entity.SectionedEntityCache;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Extends the base living entity class to provide a {@link NearbyEntityListenerMulti} which will handle the
 * child {@link NearbyEntityListenerProvider}s of AI tasks attached to this entity.
 */
@Mixin(Entity.class)
public class EntityMixin implements NearbyEntityListenerProvider {
    private NearbyEntityListenerMulti tracker = null;
    //Remembered for listeners that are added after the entity was added to the world
    @Unique
    private SectionedEntityCache<? extends EntityLike> registeredCache = null;
    @Unique
    private ChunkSectionPos registeredPos = null;

    @Override
    @Nullable
    public NearbyEntityListenerMulti getListener() {
        return this.tracker;
    }

    @Override
    public void addListener(NearbyEntityListener listener) {
        if (this.tracker == null) {
            this.tracker = new NearbyEntityListenerMulti();
            if (this.registeredPos != null) {
                this.tracker.forEachChunkInRangeChange(this.registeredCache, null, this.registeredPos);
            }
        }
        this.tracker.addListener(listener);
    }

    @Override
    public void updateListenerRegistration(SectionedEntityCache<? extends EntityLike> entityCache, @Nullable ChunkSectionPos prevPos, @Nullable ChunkSectionPos newPos) {
        this.registeredCache = newPos == null ? null : entityCache;
        this.registeredPos = newPos;
        if (this.tracker != null) {
            this.tracker.forEachChunkInRangeChange(entityCache, prevPos, newPos);
        }
    }
}
