package me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.sleeping.hopper;

import me.jellysquid.mods.lithium.common.block.entity.SleepingBlockEntity;
import me.jellysquid.mods.lithium.common.block.entity.SleepingHopper;
import me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.sleeping.WorldAccessor;
import me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.sleeping.WrappedBlockEntityTickInvokerAccessor;
import net.minecraft.block.BlockState;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.BlockEntityTickInvoker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

@Mixin(HopperBlockEntity.class)
public class HopperBlockEntityMixin extends BlockEntity implements SleepingBlockEntity, SleepingHopper {

    @Shadow
    private long lastTickTime;

    @Shadow
    private native boolean needsCooldown();

    @Unique
    private WrappedBlockEntityTickInvokerAccessor tickWrapper = null;
    @Unique
    private BlockEntityTickInvoker sleepingTicker = null;

    @Override
    public WrappedBlockEntityTickInvokerAccessor getTickWrapper() {
        return tickWrapper;
    }

    @Override
    public void setTickWrapper(WrappedBlockEntityTickInvokerAccessor tickWrapper) {
        this.tickWrapper = tickWrapper;
        this.setSleepingTicker(null);
    }

    @Override
    public BlockEntityTickInvoker getSleepingTicker() {
        return sleepingTicker;
    }

    @Override
    public void setSleepingTicker(BlockEntityTickInvoker sleepingTicker) {
        this.sleepingTicker = sleepingTicker;
    }

    public HopperBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Inject(
            method = "insertAndExtract",
            at = @At(value = "RETURN", ordinal = 2)
    )
    private static void sleepIfNoCooldownAndLocked(World world, BlockPos pos, BlockState state, HopperBlockEntity blockEntity, BooleanSupplier booleanSupplier, CallbackInfoReturnable<Boolean> cir) {
        if (!((HopperBlockEntityMixin) (Object) blockEntity).needsCooldown() &&
                !((HopperBlockEntityMixin) (Object) blockEntity).isSleeping() &&
                !state.get(HopperBlock.ENABLED)) {
            ((HopperBlockEntityMixin) (Object) blockEntity).startSleeping();
        }
    }

    @Override
    public boolean startSleeping() {
        if (this.isSleeping()) {
            return false;
        }

        WrappedBlockEntityTickInvokerAccessor tickWrapper = this.getTickWrapper();
        if (tickWrapper != null) {
            this.setSleepingTicker(tickWrapper.getWrapped());
            tickWrapper.callSetWrapped(SleepingBlockEntity.SLEEPING_BLOCK_ENTITY_TICKER);

            // Set the last tick time to max value, so other hoppers transferring into this hopper will set it to 7gt
            // cooldown. Then when waking up, we make sure to not tick this hopper in the same gametick.
            // This makes the observable hopper cooldown not be different from vanilla.
            // For hoppers that are not ticking anymore, the cooldown is corrected in handleCooldownWhileSleeping.
            this.lastTickTime = Long.MAX_VALUE;
            return true;
        }
        return false;
    }

    @ModifyVariable(
            method = "setTransferCooldown",
            at = @At("HEAD"),
            argsOnly = true
    )
    private int handleCooldownWhileSleeping(int transferCooldown) {
        if (transferCooldown == 7 && this.lastTickTime == Long.MAX_VALUE) {
            if (this.isInTickingPosition()) {
                if (((WorldAccessor) this.world).isIteratingTickingBlockEntities()) {
                    this.sleepOnlyCurrentTick();
                } else {
                    //Transfer caused by an item entity: This hopper is ticked normally afterwards
                    this.wakeUpNow();
                }
                return 7;
            }
            //In vanilla, the last tick time of this hopper is before the last tick time of the transferring hopper.
            this.lastTickTime = Long.MIN_VALUE;
            this.wakeUpNow();
            return 8;
        }
        if (transferCooldown > 0) {
            this.wakeUpNow();
        }
        return transferCooldown;
    }

    @Override
    public void lithium$handleTransferFromHopperBeforeItsTick() {
        if (this.lastTickTime == Long.MAX_VALUE && this.isInTickingPosition()) {
            //If this hopper was already ticked in this game tick, the later last tick time leads to the same cooldown
            this.lastTickTime = this.world.getTime() - 1;
            this.wakeUpNow();
        }
    }

    @Unique
    private boolean isInTickingPosition() {
        return this.world != null && this.world.shouldTickBlockPos(this.pos) && this.world.getWorldBorder().contains(this.pos);
    }
}
