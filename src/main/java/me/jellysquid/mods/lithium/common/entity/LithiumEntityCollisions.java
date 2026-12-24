package me.jellysquid.mods.lithium.common.entity;

import me.jellysquid.mods.lithium.common.entity.movement.ChunkAwareBlockCollisionSweeper;
import me.jellysquid.mods.lithium.common.util.Pos;
import me.jellysquid.mods.lithium.common.world.WorldHelper;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.CollisionView;
import net.minecraft.world.EntityView;
import net.minecraft.world.World;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class LithiumEntityCollisions {
    public static final double EPSILON = 1.0E-7D;

    /**
     * [VanillaCopy] CollisionView#getBlockCollisions(Entity, Box)
     * This is a much, much faster implementation which uses simple collision testing against full-cube block shapes.
     * Checks against the world border are replaced with our own optimized functions which do not go through the
     * VoxelShape system.
     *
     * @return the shapes, where the last shape is the same as in vanilla
     */
    public static List<VoxelShape> getBlockCollisions(World world, @Nullable Entity entity, Box box) {
        return new ChunkAwareBlockCollisionSweeper(world, entity, box).collectAll();
    }

    /***
     * @return True if the box (possibly that of an entity's) collided with any blocks
     */
    public static boolean doesBoxCollideWithBlocks(World world, @Nullable Entity entity, Box box) {
        final ChunkAwareBlockCollisionSweeper sweeper = new ChunkAwareBlockCollisionSweeper(world, entity, box);

        final VoxelShape shape = sweeper.computeNext();

        return shape != null && !shape.isEmpty();
    }

    /**
     * @return True if the box (possibly that of an entity's) collided with any other hard entities
     */
    public static boolean doesBoxCollideWithHardEntities(EntityView view, @Nullable Entity entity, Box box) {
        if (isBoxEmpty(box)) {
            return false;
        }

        box = box.expand(EPSILON);
        for (Entity otherEntity : WorldHelper.getEntitiesForCollision(view, box, entity)) {
            if (hasHardCollision(entity, otherEntity)) {
                return true;
            }
        }
        return false;
    }

    /**
     * [VanillaCopy] EntityView#getEntityCollisions
     * Only accesses entities that possibly have hard collisions.
     * <p>
     * Other mods inject at the end of this method to add their own shapes, e.g. Mine Cells for the borders of its rooms.
     * Therefore, the signature must not change, there must only be one return statement, and entity movement has to
     * respect all returned shapes.
     *
     * @param includeWorldBorder whether the world border is added when it is close enough to collide with the entity
     */
    public static List<VoxelShape> getEntityWorldBorderCollisions(World world, @Nullable Entity entity, Box box, boolean includeWorldBorder) {
        ArrayList<VoxelShape> shapes = new ArrayList<>();
        if (!isBoxEmpty(box)) {
            for (Entity otherEntity : WorldHelper.getEntitiesForCollision(world, box.expand(EPSILON), entity)) {
                if (hasHardCollision(entity, otherEntity)) {
                    shapes.add(VoxelShapes.cuboid(otherEntity.getBoundingBox()));
                }
            }
            VoxelShape worldBorderShape = includeWorldBorder ? getWorldBorderCollision(world, entity, box) : null;
            if (worldBorderShape != null) {
                shapes.add(worldBorderShape);
            }
        }
        return shapes;
    }

    /**
     * {@link Entity#isCollidable()} returns false by default, designed to be overridden by
     * entities whose collisions should be "hard" (boats and shulkers, for now).
     * <p>
     * {@link Entity#collidesWith(Entity)} only allows hard collisions if the calling entity is not riding
     * otherEntity as a vehicle.
     */
    private static boolean hasHardCollision(@Nullable Entity entity, Entity otherEntity) {
        return entity == null ? otherEntity.isCollidable() : entity.collidesWith(otherEntity);
    }

    /**
     * This provides a faster check for seeing if an entity is within the world border as it avoids going through
     * the slower shape system.
     *
     * @return True if the {@param box} is fully within the {@param border}, otherwise false.
     */
    public static boolean isWithinWorldBorder(WorldBorder border, Box box) {
        double wboxMinX = Math.floor(border.getBoundWest());
        double wboxMinZ = Math.floor(border.getBoundNorth());

        double wboxMaxX = Math.ceil(border.getBoundEast());
        double wboxMaxZ = Math.ceil(border.getBoundSouth());

        return box.minX >= wboxMinX && box.minX <= wboxMaxX && box.minZ >= wboxMinZ && box.minZ <= wboxMaxZ &&
                box.maxX >= wboxMinX && box.maxX <= wboxMaxX && box.maxZ >= wboxMinZ && box.maxZ <= wboxMaxZ;
    }


    private static boolean isBoxEmpty(Box box) {
        return box.getAverageSideLength() <= EPSILON;
    }

    public static boolean doesBoxCollideWithWorldBorder(CollisionView collisionView, Entity entity, Box box) {
        if (isWithinWorldBorder(collisionView.getWorldBorder(), box)) {
            return false;
        } else {
            VoxelShape worldBorderShape = getWorldBorderCollision(collisionView, entity, box);
            return worldBorderShape != null && VoxelShapes.matchesAnywhere(worldBorderShape, VoxelShapes.cuboid(box), BooleanBiFunction.AND);
        }
    }

    /**
     * [VanillaCopy] CollisionView#getWorldBorderCollisions(Entity, Box)
     */
    public static @Nullable VoxelShape getWorldBorderCollision(CollisionView collisionView, @Nullable Entity entity, Box box) {
        if (entity == null) {
            return null;
        }
        WorldBorder worldBorder = collisionView.getWorldBorder();
        return worldBorder.canCollide(entity, box) ? worldBorder.asVoxelShape() : null;
    }

    /**
     * Must not be used for movement smaller than {@link #EPSILON}, because any shape would clip the movement to 0.
     *
     * @return The collision shape of the block at the bottom center of the box at its position in the world
     */
    public static @Nullable VoxelShape getCollisionShapeBelowEntity(World world, @Nullable Entity entity, Box entityBoundingBox) {
        int x = MathHelper.floor(entityBoundingBox.minX + (entityBoundingBox.maxX - entityBoundingBox.minX) / 2);
        int y = MathHelper.floor(entityBoundingBox.minY);
        int z = MathHelper.floor(entityBoundingBox.minZ + (entityBoundingBox.maxZ - entityBoundingBox.minZ) / 2);
        if (world.isOutOfHeightLimit(y)) {
            return null;
        }
        Chunk chunk = world.getChunk(Pos.ChunkCoord.fromBlockCoord(x), Pos.ChunkCoord.fromBlockCoord(z), ChunkStatus.FULL, false);
        if (chunk != null) {
            ChunkSection cachedChunkSection = chunk.getSectionArray()[Pos.SectionYIndex.fromBlockCoord(world, y)];
            VoxelShape shape = cachedChunkSection.getBlockState(x & 15, y & 15, z & 15).getCollisionShape(world, new BlockPos(x, y, z), entity == null ? ShapeContext.absent() : ShapeContext.of(entity));
            if (shape == null) { //should never be null, but this was observed with other mods
                return null;
            }
            return shape.offset(x, y, z);
        }
        return null;
    }
}
