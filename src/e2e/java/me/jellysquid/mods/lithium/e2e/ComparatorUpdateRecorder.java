package me.jellysquid.mods.lithium.e2e;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Records the signal strength that comparators can see whenever an inventory sends a comparator update.
 */
public class ComparatorUpdateRecorder {
    private static final Map<BlockPos, List<Integer>> RECORDINGS = new HashMap<>();

    public static void start(BlockPos pos) {
        RECORDINGS.put(pos.toImmutable(), new ArrayList<>());
    }

    public static List<Integer> stop(BlockPos pos) {
        return RECORDINGS.remove(pos);
    }

    public static void onUpdate(World world, BlockPos pos) {
        List<Integer> recording = RECORDINGS.get(pos);
        if (recording != null) {
            BlockState state = world.getBlockState(pos);
            recording.add(state.getComparatorOutput(world, pos));
        }
    }
}
