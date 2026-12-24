package me.jellysquid.mods.lithium.e2e.mixin;

import me.jellysquid.mods.lithium.e2e.TestRunner;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {
    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"))
    private void tickTests(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        TestRunner.tick((MinecraftServer) (Object) this);
    }
}
