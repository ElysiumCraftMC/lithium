package me.jellysquid.mods.lithium.common.explosion;

import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.block.BlockState;

import java.util.Arrays;

/**
 * Direct-mapped cache of the block states and explosion resistances that were already looked up by one explosion. About
 * 1000 rays are cast through the blocks around the explosion, so each block is visited many times.
 */
public class ExplosionBlockCache {
    private static final int SIZE = 1 << 9;
    private static final int MASK = SIZE - 1;
    /**
     * Packed position that is outside the horizontal world limit, so explosions never look it up.
     */
    private static final long NO_POS = Long.MIN_VALUE;

    private static final ThreadLocal<ExplosionBlockCache> INSTANCE = ThreadLocal.withInitial(ExplosionBlockCache::new);

    private final long[] positions = new long[SIZE];
    private final BlockState[] states = new BlockState[SIZE];
    private final float[] resistances = new float[SIZE];

    public static ExplosionBlockCache getCleared() {
        ExplosionBlockCache cache = INSTANCE.get();
        Arrays.fill(cache.positions, NO_POS);
        return cache;
    }

    /**
     * @return the index of the cached block, or -1 if it is not cached
     */
    public int find(long pos) {
        int index = getIndex(pos);
        return this.positions[index] == pos ? index : -1;
    }

    public BlockState getState(int index) {
        return this.states[index];
    }

    public float getResistance(int index) {
        return this.resistances[index];
    }

    public void put(long pos, BlockState state, float resistance) {
        int index = getIndex(pos);
        this.positions[index] = pos;
        this.states[index] = state;
        this.resistances[index] = resistance;
    }

    private static int getIndex(long pos) {
        return (int) HashCommon.mix(pos) & MASK;
    }
}
