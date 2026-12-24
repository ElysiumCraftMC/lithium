package me.jellysquid.mods.lithium.common.ai.non_poi_block_search;

import me.jellysquid.mods.lithium.common.util.Pos;
import me.jellysquid.mods.lithium.common.world.WorldHelper;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;

import java.util.function.Predicate;

/**
 * Remembers which chunk sections in a box around a position might contain a block, using the palettes of the sections.
 * Never loads chunks or waits for them.
 */
public class SectionBlockFilter {
    private final int minChunkX;
    private final int minSectionY;
    private final int minChunkZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    /**
     * The sections that might contain the block. All other sections are null.
     */
    private final ChunkSection[] matchingSections;

    private boolean anyMatch;
    private boolean anyUnloadedChunk;

    public SectionBlockFilter(World world, BlockPos center, int horizontalRange, int verticalRange, Predicate<BlockState> predicate) {
        this.minChunkX = Pos.ChunkCoord.fromBlockCoord(center.getX() - horizontalRange);
        this.minChunkZ = Pos.ChunkCoord.fromBlockCoord(center.getZ() - horizontalRange);
        this.minSectionY = Math.max(Pos.SectionYCoord.fromBlockCoord(center.getY() - verticalRange), Pos.SectionYCoord.getMinYSection(world));
        int maxSectionY = Math.min(Pos.SectionYCoord.fromBlockCoord(center.getY() + verticalRange), Pos.SectionYCoord.getMaxYSectionInclusive(world));
        this.sizeX = Pos.ChunkCoord.fromBlockCoord(center.getX() + horizontalRange) - this.minChunkX + 1;
        this.sizeZ = Pos.ChunkCoord.fromBlockCoord(center.getZ() + horizontalRange) - this.minChunkZ + 1;
        this.sizeY = Math.max(0, maxSectionY - this.minSectionY + 1);
        this.matchingSections = new ChunkSection[this.sizeX * this.sizeY * this.sizeZ];

        int minSectionIndex = this.minSectionY - Pos.SectionYCoord.getMinYSection(world);
        for (int x = 0; x < this.sizeX; x++) {
            for (int z = 0; z < this.sizeZ; z++) {
                Chunk chunk = WorldHelper.getLoadedChunk(world, this.minChunkX + x, this.minChunkZ + z);
                if (chunk == null) {
                    this.anyUnloadedChunk = true;
                    continue;
                }
                ChunkSection[] sections = chunk.getSectionArray();
                for (int y = 0; y < this.sizeY; y++) {
                    ChunkSection section = sections[minSectionIndex + y];
                    if (section != null && section.hasAny(predicate)) {
                        this.matchingSections[this.getIndex(x, y, z)] = section;
                        this.anyMatch = true;
                    }
                }
            }
        }
    }

    public boolean hasAnyMatch() {
        return this.anyMatch;
    }

    /**
     * @return whether the original search has to be used, because it might load or wait for a chunk in the box
     */
    public boolean hasUnloadedChunk() {
        return this.anyUnloadedChunk;
    }

    /**
     * @return whether any section with blocks at the given y coordinate might contain the block
     */
    public boolean mayMatchAtY(int blockY) {
        int y = Pos.SectionYCoord.fromBlockCoord(blockY) - this.minSectionY;
        if (y < 0 || y >= this.sizeY) {
            return false;
        }
        int startIndex = this.getIndex(0, y, 0);
        for (int index = startIndex; index < startIndex + this.sizeX * this.sizeZ; index++) {
            if (this.matchingSections[index] != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param pos a position inside the box
     * @return the chunk section at the position if it might contain the block, otherwise null
     */
    public ChunkSection getMatchingSection(BlockPos pos) {
        int y = Pos.SectionYCoord.fromBlockCoord(pos.getY()) - this.minSectionY;
        if (y < 0 || y >= this.sizeY) {
            return null;
        }
        return this.matchingSections[this.getIndex(
                Pos.ChunkCoord.fromBlockCoord(pos.getX()) - this.minChunkX,
                y,
                Pos.ChunkCoord.fromBlockCoord(pos.getZ()) - this.minChunkZ
        )];
    }

    private int getIndex(int x, int y, int z) {
        return (y * this.sizeX + x) * this.sizeZ + z;
    }
}
