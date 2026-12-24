package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(World.class)
public interface WorldInvoker {
    @Invoker("tickBlockEntities")
    void invokeTickBlockEntities();
}
