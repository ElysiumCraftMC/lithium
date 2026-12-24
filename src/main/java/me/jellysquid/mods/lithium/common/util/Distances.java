package me.jellysquid.mods.lithium.common.util;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;

public class Distances {

    /**
     * @return the distance between a block and the closest block of a chunk section along one axis
     */
    public static int getDistanceToSection(int blockCoord, int sectionCoord) {
        int minBlockCoord = ChunkSectionPos.getBlockCoord(sectionCoord);
        return Math.max(0, Math.max(minBlockCoord - blockCoord, blockCoord - (minBlockCoord + 15)));
    }

    public static boolean isWithinSquareRadius(BlockPos origin, int radius, BlockPos pos) {
        return Math.abs(pos.getX() - origin.getX()) <= radius &&
                Math.abs(pos.getZ() - origin.getZ()) <= radius;
    }

    public static boolean isWithinCircleRadius(BlockPos origin, double radiusSq, BlockPos pos) {
        return origin.getSquaredDistance(pos) <= radiusSq;
    }
}
