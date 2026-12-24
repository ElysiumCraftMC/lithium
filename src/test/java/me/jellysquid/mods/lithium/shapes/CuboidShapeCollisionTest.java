package me.jellysquid.mods.lithium.shapes;

import me.jellysquid.mods.lithium.common.shapes.VoxelShapeMatchesAnywhere;
import me.jellysquid.mods.lithium.mixin.shapes.specialized_shapes.VoxelShapesMixin;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Compares the specialized cuboid shapes to vanilla. Mixins are not applied in unit tests, so {@link VoxelShapes}
 * creates the vanilla shapes here.
 */
public class CuboidShapeCollisionTest {
    private static final double[] BOUNDARY_OFFSETS = {0, 0, 1e-7, -1e-7, 2e-7, -2e-7, 5e-8, -5e-8, 1e-6, -1e-6};

    private record ShapePair(VoxelShape vanilla, VoxelShape lithium) {
    }

    private static double[] randomRange(Random random) {
        double steps = random.nextInt(3) == 0 ? 10 : 1 << random.nextInt(4);
        int a = random.nextInt((int) steps);
        int b = a + 1 + random.nextInt((int) steps - a);
        return new double[]{a / steps, b / steps};
    }

    private static ShapePair randomShapes(Random random, boolean allowOffset) {
        double[] x = randomRange(random), y = randomRange(random), z = randomRange(random);
        VoxelShape vanilla = VoxelShapes.cuboidUnchecked(x[0], y[0], z[0], x[1], y[1], z[1]);
        VoxelShape lithium = VoxelShapesMixin.cuboidUnchecked(x[0], y[0], z[0], x[1], y[1], z[1]);
        if (allowOffset && random.nextInt(3) != 0) {
            double ox = random.nextInt(2000) - 1000, oy = random.nextInt(300) - 60, oz = random.nextInt(2000) - 1000;
            if (random.nextBoolean()) {
                oy += random.nextDouble();
            }
            vanilla = vanilla.offset(ox, oy, oz);
            lithium = lithium.offset(ox, oy, oz);
        }
        return new ShapePair(vanilla, lithium);
    }

    private static double nearBoundary(Random random, VoxelShape shape, Direction.Axis axis) {
        double min = shape.getMin(axis);
        double ret = min + (random.nextInt(11) - 1) / 8D;
        if (random.nextBoolean()) {
            ret = random.nextBoolean() ? min : shape.getMax(axis);
        }
        ret += BOUNDARY_OFFSETS[random.nextInt(BOUNDARY_OFFSETS.length)];
        for (int i = random.nextInt(3); i > 0; i--) {
            ret = random.nextBoolean() ? Math.nextUp(ret) : Math.nextDown(ret);
        }
        return ret;
    }

    private static Box randomBox(Random random, VoxelShape shape) {
        double[] min = new double[3], max = new double[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            double size = 0.1 + random.nextInt(10) * 0.1;
            double boundary = nearBoundary(random, shape, axis);
            boolean fixedMin = random.nextBoolean();
            min[axis.ordinal()] = fixedMin ? boundary : boundary - size;
            max[axis.ordinal()] = fixedMin ? boundary + size : boundary;
        }
        return new Box(min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    @Test
    public void movementIsLimitedLikeVanilla() {
        Random random = new Random(42);
        for (int i = 0; i < 3_000_000; i++) {
            ShapePair shapes = randomShapes(random, true);
            Box box = randomBox(random, shapes.vanilla);
            Direction.Axis axis = Direction.Axis.values()[random.nextInt(3)];
            double distance = switch (random.nextInt(4)) {
                case 0 -> 2e-7;
                case 1 -> random.nextInt(9) / 8D;
                default -> random.nextDouble() * 2;
            } * (random.nextBoolean() ? 1 : -1);
            assertEquals(shapes.vanilla.calculateMaxDistance(axis, box, distance), shapes.lithium.calculateMaxDistance(axis, box, distance), 0D,
                    () -> "shape " + shapes.vanilla + " " + shapes.lithium.getClass().getSimpleName() + ", box " + box + ", axis " + axis + ", distance " + distance);
        }
    }

    private static final BooleanBiFunction[] FUNCTIONS = {BooleanBiFunction.AND, BooleanBiFunction.ONLY_FIRST, BooleanBiFunction.ONLY_SECOND, BooleanBiFunction.NOT_SAME, BooleanBiFunction.OR};

    @Test
    public void matchingIsLikeVanilla() {
        Random random = new Random(43);
        int decided = 0;
        for (int i = 0; i < 3_000_000; i++) {
            ShapePair a = randomShapes(random, false);
            Box box = randomBox(random, a.vanilla);
            VoxelShape vanillaB = VoxelShapes.cuboidUnchecked(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
            VoxelShape lithiumB = VoxelShapesMixin.cuboidUnchecked(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
            if (!boundingBoxesOverlap(a.vanilla, vanillaB)) {
                continue;
            }
            BooleanBiFunction function = FUNCTIONS[random.nextInt(FUNCTIONS.length)];
            CallbackInfoReturnable<Boolean> cir = new CallbackInfoReturnable<>("matchesAnywhere", true);
            VoxelShapeMatchesAnywhere.cuboidMatchesAnywhere(a.lithium, lithiumB, function, cir);
            if (cir.isCancelled()) {
                decided++;
                assertEquals(VoxelShapes.matchesAnywhere(a.vanilla, vanillaB, function), cir.getReturnValue(), () -> a.vanilla + " " + a.lithium.getClass().getSimpleName() + " " + box + " " + java.util.Arrays.toString(new boolean[]{function.apply(true, true), function.apply(true, false), function.apply(false, true)}));
            }
        }
        assertEquals(true, decided > 100_000);
    }

    /**
     * Vanilla does not reach the optimized code otherwise.
     */
    private static boolean boundingBoxesOverlap(VoxelShape a, VoxelShape b) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (a.getMax(axis) < b.getMin(axis) - 1e-7 || b.getMax(axis) < a.getMin(axis) - 1e-7) {
                return false;
            }
        }
        return true;
    }
}
