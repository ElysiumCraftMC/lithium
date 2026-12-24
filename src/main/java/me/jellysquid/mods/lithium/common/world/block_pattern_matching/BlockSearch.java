package me.jellysquid.mods.lithium.common.world.block_pattern_matching;

import me.jellysquid.mods.lithium.common.util.Pos;
import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;

public class BlockSearch {

    /**
     * Counts blocks without loading chunks. Blocks in chunks that are not loaded are not counted.
     *
     * @return whether the box contains at least the given number of blocks of the given type
     */
    public static boolean hasAtLeast(WorldView world, BlockPos min, BlockPos max, Block block, int count) {
        int minY = Math.max(min.getY(), Pos.BlockCoord.getMinY(world));
        int maxY = Math.min(max.getY(), Pos.BlockCoord.getMaxYInclusive(world));
        for (int chunkX = Pos.ChunkCoord.fromBlockCoord(min.getX()); chunkX <= Pos.ChunkCoord.fromBlockCoord(max.getX()); chunkX++) {
            for (int chunkZ = Pos.ChunkCoord.fromBlockCoord(min.getZ()); chunkZ <= Pos.ChunkCoord.fromBlockCoord(max.getZ()); chunkZ++) {
                Chunk chunk = world.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                int minX = Math.max(min.getX(), Pos.BlockCoord.getMinInSectionCoord(chunkX));
                int maxX = Math.min(max.getX(), Pos.BlockCoord.getMaxInSectionCoord(chunkX));
                int minZ = Math.max(min.getZ(), Pos.BlockCoord.getMinInSectionCoord(chunkZ));
                int maxZ = Math.min(max.getZ(), Pos.BlockCoord.getMaxInSectionCoord(chunkZ));
                for (int sectionY = Pos.SectionYCoord.fromBlockCoord(minY); sectionY <= Pos.SectionYCoord.fromBlockCoord(maxY); sectionY++) {
                    ChunkSection section = chunk.getSectionArray()[sectionY - Pos.SectionYCoord.getMinYSection(world)];
                    if (section == null || !section.hasAny(state -> state.isOf(block))) {
                        continue;
                    }
                    for (int y = Math.max(minY, Pos.BlockCoord.getMinInSectionCoord(sectionY)); y <= Math.min(maxY, Pos.BlockCoord.getMaxInSectionCoord(sectionY)); y++) {
                        for (int z = minZ; z <= maxZ; z++) {
                            for (int x = minX; x <= maxX; x++) {
                                if (section.getBlockState(x & 15, y & 15, z & 15).isOf(block) && --count <= 0) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        }
        return count <= 0;
    }
}
