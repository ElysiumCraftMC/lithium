package me.jellysquid.mods.lithium.common.explosion;

import me.jellysquid.mods.lithium.common.util.Pos;
import me.jellysquid.mods.lithium.common.world.WorldHelper;
import me.jellysquid.mods.lithium.mixin.world.explosions.entity_raycast.VoxelShapeInvoker;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import java.util.Arrays;

/**
 * Calculates which part of an entity is exposed to an explosion. Vanilla does a normal raycast for each sampled point of
 * the entity. Only whether the ray hits anything is relevant, and all rays end at the explosion, so they pass through
 * the same blocks. Therefore, the collision boxes of the blocks are cached and the hit position is not calculated.
 */
public class ExplosionExposureCalculator {
    public static final float CHUNK_NOT_LOADED = -1.0F;

    private static final int CACHE_SIZE = 1 << 8;
    private static final int CACHE_MASK = CACHE_SIZE - 1;
    /**
     * Packed position that is outside the horizontal world limit.
     */
    private static final long NO_POS = Long.MIN_VALUE;
    private static final Box[] NO_BOXES = new Box[0];
    private static final Box[] FULL_CUBE_BOXES = new Box[]{new Box(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)};

    private static final ThreadLocal<ExplosionExposureCalculator> INSTANCE = ThreadLocal.withInitial(ExplosionExposureCalculator::new);

    private final long[] cachedPositions = new long[CACHE_SIZE];
    private final VoxelShape[] cachedShapes = new VoxelShape[CACHE_SIZE];
    private final Box[][] cachedBoxes = new Box[CACHE_SIZE][];

    private World world;
    private ShapeContext shapeContext;
    private Vec3d start;
    private Vec3d end;
    private int chunkX;
    private int chunkZ;
    private Chunk chunk;
    private boolean chunkNotLoaded;

    /**
     * [VanillaCopy] {@link net.minecraft.world.explosion.Explosion#getExposure(Vec3d, Entity)}
     *
     * @return the exposure, or {@link #CHUNK_NOT_LOADED} if a ray passes through a chunk that is not loaded. Vanilla's
     * code has to be used in that case, as it might load the chunk.
     */
    public static float getExposure(Vec3d source, Entity entity) {
        Box box = entity.getBoundingBox();
        double stepX = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double stepY = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double stepZ = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        double offsetX = (1.0 - Math.floor(1.0 / stepX) * stepX) / 2.0;
        double offsetZ = (1.0 - Math.floor(1.0 / stepZ) * stepZ) / 2.0;
        if (stepX < 0.0 || stepY < 0.0 || stepZ < 0.0) {
            return 0.0F;
        }

        ExplosionExposureCalculator calculator = INSTANCE.get();
        calculator.init(entity, source);
        try {
            int exposedPoints = 0;
            int points = 0;
            for (double x = 0.0; x <= 1.0; x += stepX) {
                for (double y = 0.0; y <= 1.0; y += stepY) {
                    for (double z = 0.0; z <= 1.0; z += stepZ) {
                        double pointX = MathHelper.lerp(x, box.minX, box.maxX) + offsetX;
                        double pointY = MathHelper.lerp(y, box.minY, box.maxY);
                        double pointZ = MathHelper.lerp(z, box.minZ, box.maxZ) + offsetZ;
                        if (!calculator.isBlocked(new Vec3d(pointX, pointY, pointZ))) {
                            exposedPoints++;
                        }
                        points++;
                        if (calculator.chunkNotLoaded) {
                            return CHUNK_NOT_LOADED;
                        }
                    }
                }
            }
            return (float) exposedPoints / (float) points;
        } finally {
            calculator.reset();
        }
    }

    private void init(Entity entity, Vec3d source) {
        this.world = entity.world;
        this.shapeContext = ShapeContext.of(entity);
        this.end = source;
        this.chunkX = Integer.MIN_VALUE;
        this.chunkZ = Integer.MIN_VALUE;
        this.chunkNotLoaded = false;
        Arrays.fill(this.cachedPositions, NO_POS);
    }

    private void reset() {
        this.world = null;
        this.shapeContext = null;
        this.start = null;
        this.end = null;
        this.chunk = null;
    }

    private boolean isBlocked(Vec3d start) {
        this.start = start;
        return BlockView.raycast(
                start, this.end, this,
                (calculator, pos) -> calculator.isBlockedBy(pos) || calculator.chunkNotLoaded ? Boolean.TRUE : null,
                calculator -> Boolean.FALSE
        );
    }

    private boolean isBlockedBy(BlockPos pos) {
        long posLong = pos.asLong();
        int index = (int) HashCommon.mix(posLong) & CACHE_MASK;
        if (this.cachedPositions[index] != posLong) {
            VoxelShape shape = this.getCollisionShape(pos);
            if (this.chunkNotLoaded) {
                return false;
            }
            this.cachedPositions[index] = posLong;
            this.cachedShapes[index] = shape;
            this.cachedBoxes[index] = getBoxes(shape);
        }

        Box[] boxes = this.cachedBoxes[index];
        return boxes.length != 0 && this.isBlockedBy(this.cachedShapes[index], boxes, pos.getX(), pos.getY(), pos.getZ());
    }

    private VoxelShape getCollisionShape(BlockPos pos) {
        if (this.world.isOutOfHeightLimit(pos.getY())) {
            return VoxelShapes.empty();
        }
        int chunkX = Pos.ChunkCoord.fromBlockCoord(pos.getX());
        int chunkZ = Pos.ChunkCoord.fromBlockCoord(pos.getZ());
        if (this.chunkX != chunkX || this.chunkZ != chunkZ) {
            //The second access keeps the chunk loaded, like the block access of the vanilla code
            this.chunk = WorldHelper.getLoadedChunk(this.world, chunkX, chunkZ) == null ? null : this.world.getChunk(chunkX, chunkZ);
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }
        if (this.chunk == null) {
            this.chunkNotLoaded = true;
            return VoxelShapes.empty();
        }
        return this.chunk.getBlockState(pos).getCollisionShape(this.world, pos, this.shapeContext);
    }

    private static Box[] getBoxes(VoxelShape shape) {
        if (shape.isEmpty()) {
            return NO_BOXES;
        }
        if (shape == VoxelShapes.fullCube()) {
            return FULL_CUBE_BOXES;
        }
        return shape.getBoundingBoxes().toArray(NO_BOXES);
    }

    /**
     * [VanillaCopy] {@link VoxelShape#raycast(Vec3d, Vec3d, BlockPos)}, without calculating the hit position and side.
     */
    private boolean isBlockedBy(VoxelShape shape, Box[] boxes, int blockX, int blockY, int blockZ) {
        Vec3d start = this.start;
        double deltaX = this.end.x - start.x;
        double deltaY = this.end.y - start.y;
        double deltaZ = this.end.z - start.z;
        if (deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ < 1.0E-7) {
            return false;
        }

        for (Box box : boxes) {
            if (hitsSurface(box, blockX, blockY, blockZ, start, deltaX, deltaY, deltaZ)) {
                return true;
            }
        }

        VoxelShapeInvoker shapeInvoker = (VoxelShapeInvoker) shape;
        return shape.voxels.inBoundsAndContains(
                shapeInvoker.lithium$getCoordIndex(Direction.Axis.X, start.x + deltaX * 0.001 - (double) blockX),
                shapeInvoker.lithium$getCoordIndex(Direction.Axis.Y, start.y + deltaY * 0.001 - (double) blockY),
                shapeInvoker.lithium$getCoordIndex(Direction.Axis.Z, start.z + deltaZ * 0.001 - (double) blockZ)
        );
    }

    /**
     * [VanillaCopy] {@link Box#raycast(Iterable, Vec3d, Vec3d, BlockPos)}
     */
    private static boolean hitsSurface(Box box, int blockX, int blockY, int blockZ, Vec3d start, double deltaX, double deltaY, double deltaZ) {
        double minX = box.minX + blockX;
        double minY = box.minY + blockY;
        double minZ = box.minZ + blockZ;
        double maxX = box.maxX + blockX;
        double maxY = box.maxY + blockY;
        double maxZ = box.maxZ + blockZ;

        if (deltaX > 1.0E-7) {
            if (hitsSide(deltaX, deltaY, deltaZ, minX, minY, maxY, minZ, maxZ, start.x, start.y, start.z)) {
                return true;
            }
        } else if (deltaX < -1.0E-7) {
            if (hitsSide(deltaX, deltaY, deltaZ, maxX, minY, maxY, minZ, maxZ, start.x, start.y, start.z)) {
                return true;
            }
        }

        if (deltaY > 1.0E-7) {
            if (hitsSide(deltaY, deltaZ, deltaX, minY, minZ, maxZ, minX, maxX, start.y, start.z, start.x)) {
                return true;
            }
        } else if (deltaY < -1.0E-7) {
            if (hitsSide(deltaY, deltaZ, deltaX, maxY, minZ, maxZ, minX, maxX, start.y, start.z, start.x)) {
                return true;
            }
        }

        if (deltaZ > 1.0E-7) {
            return hitsSide(deltaZ, deltaX, deltaY, minZ, minX, maxX, minY, maxY, start.z, start.x, start.y);
        } else if (deltaZ < -1.0E-7) {
            return hitsSide(deltaZ, deltaX, deltaY, maxZ, minX, maxX, minY, maxY, start.z, start.x, start.y);
        }
        return false;
    }

    private static boolean hitsSide(double deltaA, double deltaB, double deltaC, double sideA, double minB, double maxB, double minC, double maxC, double startA, double startB, double startC) {
        double distance = (sideA - startA) / deltaA;
        double b = startB + distance * deltaB;
        double c = startC + distance * deltaC;
        return 0.0 < distance && distance < 1.0 && minB - 1.0E-7 < b && b < maxB + 1.0E-7 && minC - 1.0E-7 < c && c < maxC + 1.0E-7;
    }
}
