package me.jellysquid.mods.lithium.common.ai;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.entity.ai.brain.task.LongJumpTask;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

import java.util.AbstractList;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The possible targets of a long jump, optimized for quick weighted random choice and removal. It implements the List
 * interface to work with vanilla's code, but it does not keep the order of the elements.
 * <p>
 * The weight of a target is its squared distance. Vanilla sums up the weights of all targets (more than 1000 for goats)
 * twice per choice, and copies the array to remove the chosen target. It repeats this until a valid target is found.
 * This groups the targets by their weight instead.
 *
 * @author 2No2Name
 */
public class LongJumpChoiceList extends AbstractList<LongJumpTask.Target> {
    public static final int MAX_RANGE = 127;

    /**
     * Lists for each combination of ranges. They must not be modified, but copied instead.
     */
    private static final ConcurrentHashMap<Integer, LongJumpChoiceList> TEMPLATES = new ConcurrentHashMap<>();

    private final BlockPos origin;
    /**
     * For each squared distance, the offsets to the origin. Null if there are no positions with the distance.
     */
    private final IntArrayList[] offsetsByDistanceSq;
    private int totalWeight;
    private int size;

    private LongJumpChoiceList(int horizontalRange, int verticalRange) {
        this.origin = BlockPos.ORIGIN;
        this.offsetsByDistanceSq = new IntArrayList[2 * horizontalRange * horizontalRange + verticalRange * verticalRange + 1];
        for (int x = -horizontalRange; x <= horizontalRange; x++) {
            for (int y = -verticalRange; y <= verticalRange; y++) {
                for (int z = -horizontalRange; z <= horizontalRange; z++) {
                    int distanceSq = x * x + y * y + z * z;
                    if (distanceSq == 0) {
                        continue;
                    }
                    IntArrayList offsets = this.offsetsByDistanceSq[distanceSq];
                    if (offsets == null) {
                        this.offsetsByDistanceSq[distanceSq] = offsets = new IntArrayList();
                    }
                    offsets.add(packOffset(x, y, z));
                    this.totalWeight += distanceSq;
                    this.size++;
                }
            }
        }
    }

    private LongJumpChoiceList(BlockPos origin, LongJumpChoiceList template) {
        this.origin = origin;
        this.offsetsByDistanceSq = new IntArrayList[template.offsetsByDistanceSq.length];
        for (int i = 0; i < this.offsetsByDistanceSq.length; i++) {
            IntArrayList offsets = template.offsetsByDistanceSq[i];
            if (offsets != null) {
                this.offsetsByDistanceSq[i] = offsets.clone();
            }
        }
        this.totalWeight = template.totalWeight;
        this.size = template.size;
    }

    /**
     * @return a new list of all positions in the box around the center position, except the center position itself
     */
    public static LongJumpChoiceList forCenter(BlockPos center, int horizontalRange, int verticalRange) {
        LongJumpChoiceList template = TEMPLATES.computeIfAbsent(horizontalRange << 8 | verticalRange,
                ranges -> new LongJumpChoiceList(ranges >> 8, ranges & 0xFF));
        return new LongJumpChoiceList(center.toImmutable(), template);
    }

    /**
     * Removes and returns a random target. The probability of each target is proportional to its squared distance.
     */
    public LongJumpTask.Target removeRandom(Random random) {
        if (this.size == 0) {
            return null;
        }
        int weight = random.nextInt(this.totalWeight);
        for (int distanceSq = 1; ; distanceSq++) {
            IntArrayList offsets = this.offsetsByDistanceSq[distanceSq];
            if (offsets != null) {
                weight -= distanceSq * offsets.size();
                if (weight < 0) {
                    return this.removeTarget(distanceSq, random.nextInt(offsets.size()));
                }
            }
        }
    }

    private LongJumpTask.Target removeTarget(int distanceSq, int indexInGroup) {
        IntArrayList offsets = this.offsetsByDistanceSq[distanceSq];
        LongJumpTask.Target target = this.createTarget(distanceSq, offsets.getInt(indexInGroup));
        // The order does not matter, so the last element can take the place of the removed one
        int lastOffset = offsets.removeInt(offsets.size() - 1);
        if (indexInGroup < offsets.size()) {
            offsets.set(indexInGroup, lastOffset);
        }
        this.totalWeight -= distanceSq;
        this.size--;
        return target;
    }

    private LongJumpTask.Target createTarget(int distanceSq, int offset) {
        return new LongJumpTask.Target(this.origin.add(unpackX(offset), unpackY(offset), unpackZ(offset)), distanceSq);
    }

    private static int packOffset(int x, int y, int z) {
        return x + 128 | y + 128 << 8 | z + 128 << 16;
    }

    private static int unpackX(int offset) {
        return (offset & 0xFF) - 128;
    }

    private static int unpackY(int offset) {
        return (offset >> 8 & 0xFF) - 128;
    }

    private static int unpackZ(int offset) {
        return (offset >> 16 & 0xFF) - 128;
    }

    @Override
    public LongJumpTask.Target get(int index) {
        for (int distanceSq = 1; index >= 0 && distanceSq < this.offsetsByDistanceSq.length; distanceSq++) {
            IntArrayList offsets = this.offsetsByDistanceSq[distanceSq];
            if (offsets != null) {
                if (index < offsets.size()) {
                    return this.createTarget(distanceSq, offsets.getInt(index));
                }
                index -= offsets.size();
            }
        }
        throw new IndexOutOfBoundsException();
    }

    @Override
    public LongJumpTask.Target remove(int index) {
        for (int distanceSq = 1; index >= 0 && distanceSq < this.offsetsByDistanceSq.length; distanceSq++) {
            IntArrayList offsets = this.offsetsByDistanceSq[distanceSq];
            if (offsets != null) {
                if (index < offsets.size()) {
                    return this.removeTarget(distanceSq, index);
                }
                index -= offsets.size();
            }
        }
        throw new IndexOutOfBoundsException();
    }

    @Override
    public int size() {
        return this.size;
    }
}
