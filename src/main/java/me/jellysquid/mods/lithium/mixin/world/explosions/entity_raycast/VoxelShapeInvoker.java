package me.jellysquid.mods.lithium.mixin.world.explosions.entity_raycast;

import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(VoxelShape.class)
public interface VoxelShapeInvoker {
    @Invoker("getCoordIndex")
    int lithium$getCoordIndex(Direction.Axis axis, double coord);
}
