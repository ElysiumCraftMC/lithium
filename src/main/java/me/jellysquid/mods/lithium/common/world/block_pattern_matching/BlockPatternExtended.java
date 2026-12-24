package me.jellysquid.mods.lithium.common.world.block_pattern_matching;

import net.minecraft.block.Block;

public interface BlockPatternExtended {
    /**
     * Allows skipping the expensive search for the pattern when there are not enough blocks of one type.
     *
     * @param block a block that is required by the pattern
     * @param count the number of these blocks in the pattern
     */
    void setRequiredBlock(Block block, int count);
}
