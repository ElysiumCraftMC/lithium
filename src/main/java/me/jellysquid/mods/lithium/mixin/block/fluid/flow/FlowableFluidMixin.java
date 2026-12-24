package me.jellysquid.mods.lithium.mixin.block.fluid.flow;

import com.google.common.collect.Maps;
import me.jellysquid.mods.lithium.common.util.DirectionConstants;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Vanilla searches the closest hole with a depth-first search that visits the same positions again for each path that
 * leads to them. This uses a breadth-first search from all possible flow directions at once, which visits each position
 * only once and stops as soon as the closest holes are found.
 */
@Mixin(FlowableFluid.class)
public abstract class FlowableFluidMixin {
    private static final int MAX_SEARCH_RADIUS = 16;

    @Shadow
    public abstract Fluid getFlowing();

    @Shadow
    protected abstract int getFlowSpeed(WorldView world);

    @Shadow
    protected abstract FluidState getUpdatedState(WorldView world, BlockPos pos, BlockState state);

    @Shadow
    protected abstract boolean isMatchingAndStill(FluidState state);

    @Shadow
    protected abstract boolean receivesFlow(Direction face, BlockView world, BlockPos pos, BlockState state, BlockPos fromPos, BlockState fromState);

    @Shadow
    protected abstract boolean canFill(BlockView world, BlockPos pos, BlockState state, Fluid fluid);

    /**
     * Vanilla's check whether there is a hole at fromPos, which is the position below pos.
     */
    @Shadow
    protected abstract boolean method_15736(BlockView world, Fluid fluid, BlockPos pos, BlockState state, BlockPos fromPos, BlockState fromState);

    /**
     * @author 2No2Name
     * @reason Faster implementation
     */
    @Inject(
            method = "getSpread(Lnet/minecraft/world/WorldView;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;)Ljava/util/Map;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void getSpreadFaster(WorldView world, BlockPos pos, BlockState state, CallbackInfoReturnable<Map<Direction, FluidState>> cir) {
        int searchDistance = this.getFlowSpeed(world);
        int radius = searchDistance + 1;
        if (searchDistance < 0 || radius > MAX_SEARCH_RADIUS) {
            return;
        }

        Map<Direction, FluidState> spread = Maps.newEnumMap(Direction.class);
        BlockState[] neighborStates = new BlockState[DirectionConstants.HORIZONTAL.length];
        for (int i = 0; i < DirectionConstants.HORIZONTAL.length; i++) {
            Direction direction = DirectionConstants.HORIZONTAL[i];
            BlockPos neighborPos = pos.offset(direction);
            BlockState neighborState = world.getBlockState(neighborPos);
            if (!this.isMatchingAndStill(neighborState.getFluidState()) && this.receivesFlow(direction, world, pos, state, neighborPos, neighborState)) {
                FluidState newFluidState = this.getUpdatedState(world, neighborPos, neighborState);
                if (this.canFill(world, neighborPos, neighborState, newFluidState.getFluid())) {
                    spread.put(direction, newFluidState);
                    neighborStates[i] = neighborState;
                }
            }
        }

        if (spread.size() > 1) {
            BlockPos downPos = pos.down();
            if (!this.isMatchingAndStill(state.getFluidState()) && this.method_15736(world, this.getFlowing(), pos, state, downPos, world.getBlockState(downPos))) {
                // The start position is a hole itself. Vanilla's search only finds it after going in a circle.
                return;
            }
            this.keepDirectionsToClosestHole(world, pos, neighborStates, searchDistance, spread);
        }
        cir.setReturnValue(spread);
    }

    private void keepDirectionsToClosestHole(WorldView world, BlockPos startPos, BlockState[] neighborStates, int searchDistance, Map<Direction, FluidState> spread) {
        int radius = searchDistance + 1;
        int rowLength = 2 * radius + 1;
        int startIndex = radius * rowLength + radius;

        BlockState[] blockStates = new BlockState[rowLength * rowLength];
        // For each position, one bit for each direction of the first step of all shortest paths to the position
        byte[] firstSteps = new byte[rowLength * rowLength];
        // The distance at which each position was reached first. Only valid if the first steps are not 0
        byte[] distances = new byte[rowLength * rowLength];
        int[] currentPositions = new int[(radius + 1) * (radius + 1)];
        int[] nextPositions = new int[(radius + 1) * (radius + 1)];
        int numPositions = 0;

        for (int i = 0; i < DirectionConstants.HORIZONTAL.length; i++) {
            if (neighborStates[i] != null) {
                Direction direction = DirectionConstants.HORIZONTAL[i];
                int index = startIndex + direction.getOffsetX() * rowLength + direction.getOffsetZ();
                blockStates[index] = neighborStates[i];
                firstSteps[index] = (byte) (1 << i);
                currentPositions[numPositions++] = index;
            }
        }

        BlockPos.Mutable pos = new BlockPos.Mutable();
        BlockPos.Mutable targetPos = new BlockPos.Mutable();
        Fluid flowingFluid = this.getFlowing();
        int closestHoleFirstSteps = 0;
        for (int distance = 0; numPositions > 0; distance++) {
            for (int i = 0; i < numPositions; i++) {
                int index = currentPositions[i];
                if ((firstSteps[index] & ~closestHoleFirstSteps) != 0) {
                    setPos(pos, startPos, index, radius, rowLength);
                    targetPos.set(pos, Direction.DOWN);
                    if (this.method_15736(world, flowingFluid, pos, blockStates[index], targetPos, world.getBlockState(targetPos))) {
                        closestHoleFirstSteps |= firstSteps[index];
                    }
                }
            }
            if (closestHoleFirstSteps != 0) {
                for (int i = 0; i < DirectionConstants.HORIZONTAL.length; i++) {
                    if ((closestHoleFirstSteps & 1 << i) == 0) {
                        spread.remove(DirectionConstants.HORIZONTAL[i]);
                    }
                }
                return;
            }
            if (distance >= searchDistance) {
                return;
            }

            int numNextPositions = 0;
            for (int i = 0; i < numPositions; i++) {
                int index = currentPositions[i];
                setPos(pos, startPos, index, radius, rowLength);
                for (Direction direction : DirectionConstants.HORIZONTAL) {
                    int targetIndex = index + direction.getOffsetX() * rowLength + direction.getOffsetZ();
                    // Positions that were reached earlier can be skipped: The first steps leading to them have a
                    // shorter path to all holes behind them. The same applies to paths through the start position.
                    byte targetFirstSteps = firstSteps[targetIndex];
                    if (targetIndex == startIndex || targetFirstSteps != 0 && distances[targetIndex] <= distance
                            || (firstSteps[index] & ~targetFirstSteps) == 0) {
                        continue;
                    }
                    targetPos.set(pos, direction);
                    BlockState targetState = blockStates[targetIndex];
                    if (targetState == null) {
                        blockStates[targetIndex] = targetState = world.getBlockState(targetPos);
                    }
                    if (!this.isMatchingAndStill(targetState.getFluidState())
                            && this.canFill(world, targetPos, targetState, flowingFluid)
                            && this.receivesFlow(direction, world, pos, blockStates[index], targetPos, targetState)) {
                        if (targetFirstSteps == 0) {
                            nextPositions[numNextPositions++] = targetIndex;
                            distances[targetIndex] = (byte) (distance + 1);
                        }
                        firstSteps[targetIndex] |= firstSteps[index];
                    }
                }
            }

            int[] positions = currentPositions;
            currentPositions = nextPositions;
            nextPositions = positions;
            numPositions = numNextPositions;
        }
    }

    private static void setPos(BlockPos.Mutable pos, BlockPos startPos, int index, int radius, int rowLength) {
        pos.set(startPos, index / rowLength - radius, 0, index % rowLength - radius);
    }
}
