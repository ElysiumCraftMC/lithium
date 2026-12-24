package me.jellysquid.mods.lithium.mixin.entity.collisions.movement;

import me.jellysquid.mods.lithium.common.entity.LazyEntityCollisions;
import me.jellysquid.mods.lithium.common.entity.LithiumEntityCollisions;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(Entity.class)
public class EntityMixin {
    @Redirect(
            method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/World;getEntityCollisions(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/util/List;"
            )
    )
    private List<VoxelShape> getEntitiesLater(World world, Entity entity, Box box) {
        return new LazyEntityCollisions(world, entity, box);
    }

    /**
     * @author 2No2Name
     * @reason Replace with optimized implementation
     */
    @Overwrite
    public static Vec3d adjustMovementForCollisions(@Nullable Entity entity, Vec3d movement, Box entityBoundingBox, World world, List<VoxelShape> collisions) {
        double velX = movement.x;
        double velY = movement.y;
        double velZ = movement.z;
        //The reduced collision volume must be thicker than the epsilon that is used for matching shapes
        boolean isVerticalOnly = velX == 0 && velZ == 0 && Math.abs(velY) > 10 * LithiumEntityCollisions.EPSILON;
        Box vanillaMovementSpace = entityBoundingBox.stretch(movement);
        Box movementSpace;
        if (isVerticalOnly) {
            if (velY < 0) {
                //Check block directly below center of entity first
                VoxelShape voxelShape = LithiumEntityCollisions.getCollisionShapeBelowEntity(world, entity, entityBoundingBox);
                if (voxelShape != null) {
                    double v = voxelShape.calculateMaxDistance(Direction.Axis.Y, entityBoundingBox, velY);
                    if (v == 0) {
                        return Vec3d.ZERO;
                    }
                }
                //Reduced collision volume optimization for entities that are just standing around
                movementSpace = new Box(entityBoundingBox.minX, entityBoundingBox.minY + velY, entityBoundingBox.minZ, entityBoundingBox.maxX, entityBoundingBox.minY, entityBoundingBox.maxZ);
            } else {
                movementSpace = new Box(entityBoundingBox.minX, entityBoundingBox.maxY, entityBoundingBox.minZ, entityBoundingBox.maxX, entityBoundingBox.maxY + velY, entityBoundingBox.maxZ);
            }
        } else {
            movementSpace = vanillaMovementSpace;
        }

        List<VoxelShape> blockCollisions = LithiumEntityCollisions.getBlockCollisions(world, entity, movementSpace);
        VoxelShape worldBorderCollision = LithiumEntityCollisions.getWorldBorderCollision(world, entity, vanillaMovementSpace);

        if (velY != 0.0) {
            velY = lithiumLimitMovement(Direction.Axis.Y, entityBoundingBox, velY, blockCollisions, collisions, worldBorderCollision);
            if (isVerticalOnly && velY != 0.0 && Math.abs(velY) < LithiumEntityCollisions.EPSILON) {
                //Vanilla clips this movement to 0 if there is any later shape, including those that are not in the reduced collision volume
                blockCollisions = LithiumEntityCollisions.getBlockCollisions(world, entity, vanillaMovementSpace);
                velY = lithiumLimitMovement(Direction.Axis.Y, entityBoundingBox, movement.y, blockCollisions, collisions, worldBorderCollision);
            }
            if (velY != 0.0) {
                entityBoundingBox = entityBoundingBox.offset(0.0, velY, 0.0);
            }
        }
        boolean velXSmallerVelZ = Math.abs(velX) < Math.abs(velZ);
        if (velXSmallerVelZ) {
            velZ = lithiumLimitMovement(Direction.Axis.Z, entityBoundingBox, velZ, blockCollisions, collisions, worldBorderCollision);
            if (velZ != 0.0) {
                entityBoundingBox = entityBoundingBox.offset(0.0, 0.0, velZ);
            }
        }
        if (velX != 0.0) {
            velX = lithiumLimitMovement(Direction.Axis.X, entityBoundingBox, velX, blockCollisions, collisions, worldBorderCollision);
            if (velX != 0.0) {
                entityBoundingBox = entityBoundingBox.offset(velX, 0.0, 0.0);
            }
        }
        if (!velXSmallerVelZ && velZ != 0.0) {
            velZ = lithiumLimitMovement(Direction.Axis.Z, entityBoundingBox, velZ, blockCollisions, collisions, worldBorderCollision);
        }
        return new Vec3d(velX, velY, velZ);
    }

    /**
     * Vanilla order: entities, world border, blocks. {@link VoxelShapes#calculateMaxOffset(Direction.Axis, Box, Iterable, double)}
     * clips movement smaller than 1e-7 to 0 before testing each shape, but not after testing the last shape. Therefore,
     * the last block must be tested last. The order of the other shapes does not matter, so blocks are tested before
     * the entities to avoid having to search for entities.
     */
    @Unique
    private static double lithiumLimitMovement(Direction.Axis axis, Box box, double maxDist, List<VoxelShape> blockCollisions, List<VoxelShape> entityCollisions, @Nullable VoxelShape worldBorderCollision) {
        int lastBlock = blockCollisions.size() - 1;
        for (int i = 0; i < lastBlock; i++) {
            maxDist = blockCollisions.get(i).calculateMaxDistance(axis, box, maxDist);
        }
        if (lastBlock >= 0) {
            //If the last block completely prevents the movement, the entities and the world border do not matter
            if (Math.abs(maxDist) < LithiumEntityCollisions.EPSILON || blockCollisions.get(lastBlock).calculateMaxDistance(axis, box, maxDist) == 0.0) {
                return 0.0;
            }
        }

        if (!entityCollisions.isEmpty()) {
            maxDist = VoxelShapes.calculateMaxOffset(axis, box, entityCollisions, maxDist);
        }
        if (worldBorderCollision != null) {
            maxDist = worldBorderCollision.calculateMaxDistance(axis, box, maxDist);
        }
        if (lastBlock >= 0) {
            maxDist = blockCollisions.get(lastBlock).calculateMaxDistance(axis, box, maxDist);
        }
        return maxDist;
    }
}
