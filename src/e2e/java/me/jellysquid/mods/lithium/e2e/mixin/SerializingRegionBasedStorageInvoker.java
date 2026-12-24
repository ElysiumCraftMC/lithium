package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.world.storage.SerializingRegionBasedStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

@Mixin(SerializingRegionBasedStorage.class)
public interface SerializingRegionBasedStorageInvoker<R> {
    @Invoker("get")
    Optional<R> invokeGet(long pos);
}
