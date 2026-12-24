package me.jellysquid.mods.lithium.e2e;

import net.minecraft.entity.Entity;
import net.minecraft.util.shape.VoxelShape;

/**
 * A collision shape that is only added for one entity, see {@link me.jellysquid.mods.lithium.e2e.mixin.LithiumEntityCollisionsMixin}.
 */
public class AddedCollision {
    public static Entity entity;
    public static VoxelShape shape;

    static void set(Entity entity, VoxelShape shape) {
        AddedCollision.entity = entity;
        AddedCollision.shape = shape;
    }
}
