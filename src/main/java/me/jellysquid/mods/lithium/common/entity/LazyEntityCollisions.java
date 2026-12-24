package me.jellysquid.mods.lithium.common.entity;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;

import java.util.AbstractList;
import java.util.List;

/**
 * The entity collisions inside a box, which are only searched when they are accessed for the first time. Includes the
 * shapes other mods add to {@link LithiumEntityCollisions#getEntityWorldBorderCollisions(World, Entity, Box, boolean)}.
 */
public class LazyEntityCollisions extends AbstractList<VoxelShape> {
    private final World world;
    private final Entity entity;
    private final Box box;
    private List<VoxelShape> collisions;

    public LazyEntityCollisions(World world, Entity entity, Box box) {
        this.world = world;
        this.entity = entity;
        this.box = box;
    }

    private List<VoxelShape> getCollisions() {
        if (this.collisions == null) {
            //The world border depends on the box of each single movement, so it is handled separately
            this.collisions = LithiumEntityCollisions.getEntityWorldBorderCollisions(this.world, this.entity, this.box, false);
        }
        return this.collisions;
    }

    @Override
    public VoxelShape get(int index) {
        return this.getCollisions().get(index);
    }

    @Override
    public int size() {
        return this.getCollisions().size();
    }
}
