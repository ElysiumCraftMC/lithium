package me.jellysquid.mods.lithium.common.util.tuples;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.poi.PointOfInterest;

/**
 * @param collectionOrder the order in which the points were collected, used to sort otherwise equal points
 */
public record SortedPointOfInterest(PointOfInterest poi, double distanceSq, int collectionOrder) {

    public SortedPointOfInterest(PointOfInterest poi, BlockPos origin, int collectionOrder) {
        this(poi, poi.getPos().getSquaredDistance(origin), collectionOrder);
    }

    public BlockPos getPos() {
        return this.poi.getPos();
    }

    public int getX() {
        return this.getPos().getX();
    }

    public int getY() {
        return this.getPos().getY();
    }

    public int getZ() {
        return this.getPos().getZ();
    }
}
