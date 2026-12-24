package me.jellysquid.mods.lithium.e2e.mixin;

import me.jellysquid.mods.lithium.e2e.AddedCollision;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * The same injection as in Mine Cells 1.5.8. Not applied without Lithium.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.lithium.common.entity.LithiumEntityCollisions")
public class LithiumEntityCollisionsMixin {
    @Inject(
            method = "getEntityWorldBorderCollisions(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;Z)Ljava/util/List;",
            at = @At("TAIL"),
            cancellable = true
    )
    private static void addCollision(World world, Entity entity, Box box, boolean includeWorldBorder, CallbackInfoReturnable<List<VoxelShape>> cir) {
        if (entity != null && entity == AddedCollision.entity) {
            List<VoxelShape> shapes = new ArrayList<>(cir.getReturnValue());
            shapes.add(AddedCollision.shape);
            cir.setReturnValue(shapes);
        }
    }
}
