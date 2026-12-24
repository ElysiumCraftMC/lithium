package me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.sleeping.sculk_catalyst;

import me.jellysquid.mods.lithium.common.block.entity.CursorListener;
import me.jellysquid.mods.lithium.common.block.entity.SleepingBlockEntity;
import me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.sleeping.WrappedBlockEntityTickInvokerAccessor;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.SculkCatalystBlockEntity;
import net.minecraft.block.entity.SculkSpreadManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.BlockEntityTickInvoker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SculkCatalystBlockEntity.class)
public class SculkCatalystBlockEntityMixin implements SleepingBlockEntity {
    @Shadow
    @Final
    private SculkSpreadManager spreadManager;

    private WrappedBlockEntityTickInvokerAccessor tickWrapper = null;
    private BlockEntityTickInvoker sleepingTicker = null;

    @Override
    public WrappedBlockEntityTickInvokerAccessor getTickWrapper() {
        return this.tickWrapper;
    }

    @Override
    public void setTickWrapper(WrappedBlockEntityTickInvokerAccessor tickWrapper) {
        this.tickWrapper = tickWrapper;
        this.setSleepingTicker(null);
    }

    @Override
    public BlockEntityTickInvoker getSleepingTicker() {
        return this.sleepingTicker;
    }

    @Override
    public void setSleepingTicker(BlockEntityTickInvoker sleepingTicker) {
        this.sleepingTicker = sleepingTicker;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void wakeUpOnNewCursor(BlockPos pos, BlockState state, CallbackInfo ci) {
        ((CursorListener.Provider) this.spreadManager).setCursorListener(this::wakeUpNow);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private static void sleepWithoutCursors(World world, BlockPos pos, BlockState state, SculkCatalystBlockEntity blockEntity, CallbackInfo ci) {
        if (blockEntity.getSpreadManager().getCursors().isEmpty()) {
            ((SleepingBlockEntity) blockEntity).startSleeping();
        }
    }
}
