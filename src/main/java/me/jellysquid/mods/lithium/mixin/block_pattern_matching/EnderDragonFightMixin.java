package me.jellysquid.mods.lithium.mixin.block_pattern_matching;

import me.jellysquid.mods.lithium.common.world.block_pattern_matching.BlockPatternExtended;
import net.minecraft.block.Blocks;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.entity.boss.dragon.EnderDragonFight;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonFight.class)
public class EnderDragonFightMixin {
    private static final int BEDROCK_BLOCKS_IN_PORTAL = 41;

    @Shadow
    @Final
    private BlockPattern endPortalPattern;

    @Inject(method = "<init>(Lnet/minecraft/server/world/ServerWorld;JLnet/minecraft/nbt/NbtCompound;)V", at = @At("RETURN"))
    private void initRequiredBlock(ServerWorld world, long gatewaysSeed, NbtCompound nbt, CallbackInfo ci) {
        ((BlockPatternExtended) this.endPortalPattern).setRequiredBlock(Blocks.BEDROCK, BEDROCK_BLOCKS_IN_PORTAL);
    }
}
