package me.jellysquid.mods.lithium.e2e;

import com.google.common.collect.Maps;
import me.jellysquid.mods.lithium.e2e.mixin.FlowableFluidInvoker;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.block.pattern.BlockPatternBuilder;
import net.minecraft.block.pattern.CachedBlockPosition;
import net.minecraft.entity.Entity;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.predicate.block.BlockStatePredicate;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;

import java.util.Map;

/**
 * Copies of vanilla algorithms that are replaced by optimizations. The results are compared to the results of the running
 * game, which are the results of vanilla if Lithium is not installed.
 */
public class VanillaCopies {

    /**
     * [VanillaCopy] FlowableFluid#getSpread
     */
    public static Map<Direction, FluidState> getSpread(ServerWorld world, FlowableFluid fluid, BlockPos pos, BlockState state) {
        FlowableFluidInvoker invoker = (FlowableFluidInvoker) fluid;
        int closest = 1000;
        Map<Direction, FluidState> map = Maps.newEnumMap(Direction.class);
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos neighborPos = pos.offset(direction);
            BlockState neighborState = world.getBlockState(neighborPos);
            FluidState updatedState = invoker.invokeGetUpdatedState(world, neighborPos, neighborState);
            if (invoker.invokeCanFlowThrough(world, updatedState.getFluid(), pos, state, direction, neighborPos, neighborState, neighborState.getFluidState())) {
                int distance = isHole(world, fluid, neighborPos, neighborState) ? 0 : getHoleDistance(world, fluid, neighborPos, 1, direction.getOpposite(), neighborState);
                if (distance < closest) {
                    map.clear();
                }
                if (distance <= closest) {
                    map.put(direction, updatedState);
                    closest = distance;
                }
            }
        }
        return map;
    }

    /**
     * @return the number of horizontal directions the fluid could flow to if the distances to holes were ignored
     */
    public static int countPassableDirections(ServerWorld world, FlowableFluid fluid, BlockPos pos, BlockState state) {
        FlowableFluidInvoker invoker = (FlowableFluidInvoker) fluid;
        int directions = 0;
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos neighborPos = pos.offset(direction);
            BlockState neighborState = world.getBlockState(neighborPos);
            FluidState updatedState = invoker.invokeGetUpdatedState(world, neighborPos, neighborState);
            if (invoker.invokeCanFlowThrough(world, updatedState.getFluid(), pos, state, direction, neighborPos, neighborState, neighborState.getFluidState())) {
                directions++;
            }
        }
        return directions;
    }

    private static int getHoleDistance(ServerWorld world, FlowableFluid fluid, BlockPos pos, int depth, Direction from, BlockState state) {
        FlowableFluidInvoker invoker = (FlowableFluidInvoker) fluid;
        int closest = 1000;
        for (Direction direction : Direction.Type.HORIZONTAL) {
            if (direction != from) {
                BlockPos neighborPos = pos.offset(direction);
                BlockState neighborState = world.getBlockState(neighborPos);
                if (invoker.invokeCanFlowThrough(world, fluid.getFlowing(), pos, state, direction, neighborPos, neighborState, neighborState.getFluidState())) {
                    if (isHole(world, fluid, neighborPos, neighborState)) {
                        return depth;
                    }
                    if (depth < invoker.invokeGetFlowSpeed(world)) {
                        closest = Math.min(closest, getHoleDistance(world, fluid, neighborPos, depth + 1, direction.getOpposite(), neighborState));
                    }
                }
            }
        }
        return closest;
    }

    private static boolean isHole(ServerWorld world, FlowableFluid fluid, BlockPos pos, BlockState state) {
        return ((FlowableFluidInvoker) fluid).invokeCanFlowDown(world, fluid.getFlowing(), pos, state, pos.down(), world.getBlockState(pos.down()));
    }

    /**
     * [VanillaCopy] BlockView#raycast(RaycastContext)
     */
    public static BlockHitResult raycast(ServerWorld world, RaycastContext raycastContext) {
        return BlockView.raycast(raycastContext.getStart(), raycastContext.getEnd(), raycastContext, (context, pos) -> {
            BlockState blockState = world.getBlockState(pos);
            FluidState fluidState = world.getFluidState(pos);
            Vec3d start = context.getStart();
            Vec3d end = context.getEnd();
            BlockHitResult blockHit = world.raycastBlock(start, end, pos, context.getBlockShape(blockState, world, pos), blockState);
            VoxelShape fluidShape = context.getFluidShape(fluidState, world, pos);
            BlockHitResult fluidHit = fluidShape.raycast(start, end, pos);
            double blockDistance = blockHit == null ? Double.MAX_VALUE : start.squaredDistanceTo(blockHit.getPos());
            double fluidDistance = fluidHit == null ? Double.MAX_VALUE : start.squaredDistanceTo(fluidHit.getPos());
            return blockDistance <= fluidDistance ? blockHit : fluidHit;
        }, context -> {
            Vec3d direction = context.getStart().subtract(context.getEnd());
            return BlockHitResult.createMissed(context.getEnd(), Direction.getFacing(direction.x, direction.y, direction.z), new BlockPos(context.getEnd()));
        });
    }

    /**
     * [VanillaCopy] Explosion#getExposure
     */
    public static float getExposure(ServerWorld world, Vec3d source, Entity entity) {
        Box box = entity.getBoundingBox();
        double stepX = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double stepY = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double stepZ = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        double offsetX = (1.0 - Math.floor(1.0 / stepX) * stepX) / 2.0;
        double offsetZ = (1.0 - Math.floor(1.0 / stepZ) * stepZ) / 2.0;
        if (stepX < 0.0 || stepY < 0.0 || stepZ < 0.0) {
            return 0.0F;
        }
        int exposed = 0;
        int total = 0;
        for (double x = 0.0; x <= 1.0; x += stepX) {
            for (double y = 0.0; y <= 1.0; y += stepY) {
                for (double z = 0.0; z <= 1.0; z += stepZ) {
                    Vec3d point = new Vec3d(MathHelper.lerp(x, box.minX, box.maxX) + offsetX, MathHelper.lerp(y, box.minY, box.maxY), MathHelper.lerp(z, box.minZ, box.maxZ) + offsetZ);
                    if (raycast(world, new RaycastContext(point, source, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity)).getType() == HitResult.Type.MISS) {
                        exposed++;
                    }
                    total++;
                }
            }
        }
        return (float) exposed / (float) total;
    }

    public static final String[][] END_PORTAL = {
            {"       ", "       ", "       ", "   #   ", "       ", "       ", "       "},
            {"       ", "       ", "       ", "   #   ", "       ", "       ", "       "},
            {"       ", "       ", "       ", "   #   ", "       ", "       ", "       "},
            {"  ###  ", " #   # ", "#     #", "#  #  #", "#     #", " #   # ", "  ###  "},
            {"       ", "  ###  ", " ##### ", " ##### ", " ##### ", "  ###  ", "       "}
    };

    /**
     * [VanillaCopy] The pattern of EnderDragonFight
     */
    public static BlockPattern createEndPortalPattern() {
        BlockPatternBuilder builder = BlockPatternBuilder.start();
        for (String[] aisle : END_PORTAL) {
            builder.aisle(aisle);
        }
        return builder.where('#', CachedBlockPosition.matchesBlockState(BlockStatePredicate.forBlock(Blocks.BEDROCK))).build();
    }
}
