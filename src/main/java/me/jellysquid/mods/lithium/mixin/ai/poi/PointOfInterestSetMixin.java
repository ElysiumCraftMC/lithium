package me.jellysquid.mods.lithium.mixin.ai.poi;

import me.jellysquid.mods.lithium.common.world.interests.PointOfInterestSetExtended;
import me.jellysquid.mods.lithium.common.world.interests.iterator.SinglePointOfInterestTypeFilter;
import net.minecraft.util.registry.RegistryEntry;
import net.minecraft.world.poi.PointOfInterest;
import net.minecraft.world.poi.PointOfInterestSet;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

@Mixin(PointOfInterestSet.class)
public class PointOfInterestSetMixin implements PointOfInterestSetExtended {
    //Must not be replaced with other map and set types, because the iteration order is detectable ingame.
    @Shadow
    @Final
    private Map<RegistryEntry<PointOfInterestType>, Set<PointOfInterest>> pointsOfInterestByType;

    @Override
    public void collectMatchingPoints(Predicate<RegistryEntry<PointOfInterestType>> type, PointOfInterestStorage.OccupationStatus status, Consumer<PointOfInterest> consumer) {
        if (type instanceof SinglePointOfInterestTypeFilter) {
            this.getWithSingleTypeFilter(((SinglePointOfInterestTypeFilter) type).getType(), status, consumer);
        } else {
            this.getWithDynamicTypeFilter(type, status, consumer);
        }
    }

    @Override
    public boolean hasMatchingType(Predicate<RegistryEntry<PointOfInterestType>> type) {
        if (type instanceof SinglePointOfInterestTypeFilter singleTypeFilter) {
            Set<PointOfInterest> entries = this.pointsOfInterestByType.get(singleTypeFilter.getType());
            return entries != null && !entries.isEmpty();
        }
        for (Map.Entry<RegistryEntry<PointOfInterestType>, Set<PointOfInterest>> entry : this.pointsOfInterestByType.entrySet()) {
            if (!entry.getValue().isEmpty() && type.test(entry.getKey())) {
                return true;
            }
        }
        return false;
    }

    private void getWithDynamicTypeFilter(Predicate<RegistryEntry<PointOfInterestType>> type, PointOfInterestStorage.OccupationStatus status, Consumer<PointOfInterest> consumer) {
        for (Map.Entry<RegistryEntry<PointOfInterestType>, Set<PointOfInterest>> entry : this.pointsOfInterestByType.entrySet()) {
            if (!type.test(entry.getKey())) {
                continue;
            }

            if (!entry.getValue().isEmpty()) {
                for (PointOfInterest poi : entry.getValue()) {
                    if (status.getPredicate().test(poi)) {
                        consumer.accept(poi);
                    }
                }
            }
        }
    }

    private void getWithSingleTypeFilter(RegistryEntry<PointOfInterestType> type, PointOfInterestStorage.OccupationStatus status, Consumer<PointOfInterest> consumer) {
        Set<PointOfInterest> entries = this.pointsOfInterestByType.get(type);

        if (entries == null || entries.isEmpty()) {
            return;
        }

        for (PointOfInterest poi : entries) {
            if (status.getPredicate().test(poi)) {
                consumer.accept(poi);
            }
        }
    }
}
