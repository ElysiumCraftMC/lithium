package me.jellysquid.mods.lithium.common.shapes;

import com.google.common.collect.Lists;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.util.math.AxisCycleDirection;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelSet;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.util.shape.VoxelShape;

import java.util.List;

/**
 * An efficient implementation of {@link VoxelShape} for a shape with one simple cuboid. Since there are only ever two
 * vertices in a single cuboid (the start and end points), we can eliminate needing to iterate over voxels and to find
 * vertices through using simple comparison logic to pick between either the start or end point.
 * <p>
 * Additionally, the function responsible for determining shape maxMovement has been simplified and optimized by taking
 * advantage of the fact that there is only ever one voxel in a simple cuboid shape, greatly speeding up collision
 * handling in most cases as block shapes are often nothing more than a single cuboid.
 */
public class VoxelShapeSimpleCube extends VoxelShape implements VoxelShapeCaster {
    static final double EPSILON = 1.0E-7D;

    final double minX, minY, minZ, maxX, maxY, maxZ;
    public final boolean isTiny;

    public VoxelShapeSimpleCube(VoxelSet voxels, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        super(voxels);

        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;

        this.isTiny =
                this.minX + 3 * EPSILON >= this.maxX ||
                        this.minY + 3 * EPSILON >= this.maxY ||
                        this.minZ + 3 * EPSILON >= this.maxZ;
    }

    @Override
    public VoxelShape offset(double x, double y, double z) {
        return new VoxelShapeSimpleCube(this.voxels, this.minX + x, this.minY + y, this.minZ + z, this.maxX + x, this.maxY + y, this.maxZ + z);
    }

    @Override
    public double calculateMaxDistance(AxisCycleDirection cycleDirection, Box moving, double maxDist) {
        if (Math.abs(maxDist) < EPSILON) {
            return 0.0D;
        }

        return switch (cycleDirection) {
            case NONE ->
                    limitMovement(maxDist, moving.minX, moving.maxX, moving.minY, moving.maxY, moving.minZ, moving.maxZ, this.minX, this.maxX, this.minY, this.maxY, this.minZ, this.maxZ);
            case FORWARD ->
                    limitMovement(maxDist, moving.minZ, moving.maxZ, moving.minX, moving.maxX, moving.minY, moving.maxY, this.minZ, this.maxZ, this.minX, this.maxX, this.minY, this.maxY);
            case BACKWARD ->
                    limitMovement(maxDist, moving.minY, moving.maxY, moving.minZ, moving.maxZ, moving.minX, moving.maxX, this.minY, this.maxY, this.minZ, this.maxZ, this.minX, this.maxX);
        };
    }

    private static double limitMovement(double maxDist, double bMinA, double bMaxA, double bMinB, double bMaxB, double bMinC, double bMaxC, double sMinA, double sMaxA, double sMinB, double sMaxB, double sMinC, double sMaxC) {
        double maxMovement = VoxelShapeSimpleCube.limitMovement(maxDist, sMinA, sMaxA, bMinA, bMaxA);
        if (maxMovement != maxDist && hasOverlapFIE(sMinB, sMaxB, bMinB, bMaxB) && hasOverlapFIE(sMinC, sMaxC, bMinC, bMaxC)) {
            return maxMovement;
        }
        return maxDist;
    }

    /**
     * Epsilon and < vs. <= behavior given by {@link VoxelShape#calculateMaxDistance(AxisCycleDirection, Box, double)}:
     * Box is effectively shrunk by 1e-7, comparisons always with boxcoord (+-EPSILON) < shapecoord
     * cf. {@link VoxelShape#getCoordIndex(Direction.Axis, double)}
     * <p>
     * Method named after FindIndex and Epsilon to indicate its exact behavior in the name.
     */
    static boolean hasOverlapFIE(double sMin, double sMax, double bMin, double bMax) {
        return !(bMax - EPSILON < sMin) && bMin + EPSILON < sMax;
    }

    private static double limitMovement(double maxDist, double sMin, double sMax, double bMin, double bMax) {
        double maxMovement;

        if (maxDist > 0.0D) {
            maxMovement = sMin - bMax;

            if (!(bMax - EPSILON < sMin) || maxMovement < -1.0E-7 || maxDist < maxMovement) {
                //Far enough inside to not collide with the outer wall
                //or outside the shape and still far enough away for no collision at all
                return maxDist;
            }
            //allow moving up to the shape but not into it. This also includes going backwards by at most EPSILON.
        } else {
            //whole code again, just negated for the other direction
            maxMovement = sMax - bMin;

            if (bMin + EPSILON < sMax || maxMovement > 1.0E-7 || maxDist > maxMovement) {
                //Far enough inside to not collide with the outer wall
                //or outside the shape and still far enough away for no collision at all
                return maxDist;
            }
        }

        return maxMovement;
    }

    @Override
    public List<Box> getBoundingBoxes() {
        return Lists.newArrayList(this.getBoundingBox());
    }

    @Override
    public Box getBoundingBox() {
        return new Box(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
    }

    @Override
    public double getMin(Direction.Axis axis) {
        return axis.choose(this.minX, this.minY, this.minZ);
    }

    @Override
    public double getMax(Direction.Axis axis) {
        return axis.choose(this.maxX, this.maxY, this.maxZ);
    }

    @Override
    protected double getPointPosition(Direction.Axis axis, int index) {
        if (index < 0 || index > 1) {
            throw new ArrayIndexOutOfBoundsException();
        }

        return switch (axis) {
            case X -> index == 0 ? this.minX : this.maxX;
            case Y -> index == 0 ? this.minY : this.maxY;
            case Z -> index == 0 ? this.minZ : this.maxZ;
        };

    }

    @Override
    public DoubleList getPointPositions(Direction.Axis axis) {
        return switch (axis) {
            case X -> DoubleArrayList.wrap(new double[] { this.minX, this.maxX });
            case Y -> DoubleArrayList.wrap(new double[] { this.minY, this.maxY });
            case Z -> DoubleArrayList.wrap(new double[] { this.minZ, this.maxZ });
        };

    }


    @Override
    public boolean isEmpty() {
        return this.minX >= this.maxX || this.minY >= this.maxY || this.minZ >= this.maxZ;
    }

    /**
     * Implemented like vanilla's {@link net.minecraft.util.shape.SimpleVoxelShape#getCoordIndex(Direction.Axis, double)}
     * Implemented like vanilla's {@link net.minecraft.util.shape.ArrayVoxelShape#getCoordIndex(Direction.Axis, double)}
     * These are equivalent in the case of size 1. This shape always has size 1 on all axes.
     */
    @SuppressWarnings("JavadocReference")
    @Override
    protected int getCoordIndex(Direction.Axis axis, double coord) {
        if (coord < this.getMin(axis)) {
            return -1;
        }

        if (coord >= this.getMax(axis)) {
            return 1;
        }

        return 0;
    }

    @Override
    public boolean intersects(Box box, double blockX, double blockY, double blockZ) {
        return box.minX < this.maxX + blockX - 1e-7 && this.minX + blockX < box.maxX - 1e-7 &&
                box.minY < this.maxY + blockY - 1e-7 && this.minY + blockY < box.maxY - 1e-7 &&
                box.minZ < this.maxZ + blockZ - 1e-7 && this.minZ + blockZ < box.maxZ - 1e-7;
    }


    @Override
    public void forEachBox(VoxelShapes.BoxConsumer boxConsumer) {
        boxConsumer.consume(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
    }
}
