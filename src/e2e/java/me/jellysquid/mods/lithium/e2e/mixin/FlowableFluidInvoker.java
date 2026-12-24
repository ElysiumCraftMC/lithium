package me.jellysquid.mods.lithium.e2e.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

@Mixin(FlowableFluid.class)
public interface FlowableFluidInvoker {
    @Invoker("getSpread")
    Map<Direction, FluidState> invokeGetSpread(WorldView world, BlockPos pos, BlockState state);

    @Invoker("getUpdatedState")
    FluidState invokeGetUpdatedState(WorldView world, BlockPos pos, BlockState state);

    @Invoker("getFlowSpeed")
    int invokeGetFlowSpeed(WorldView world);

    @Invoker("canFlowThrough")
    boolean invokeCanFlowThrough(BlockView world, Fluid fluid, BlockPos pos, BlockState state, Direction face, BlockPos fromPos, BlockState fromState, FluidState fluidState);

    @Invoker("method_15736")
    boolean invokeCanFlowDown(BlockView world, Fluid fluid, BlockPos pos, BlockState state, BlockPos fromPos, BlockState fromState);
}
