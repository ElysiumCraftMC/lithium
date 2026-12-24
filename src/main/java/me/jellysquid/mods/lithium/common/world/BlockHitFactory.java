package me.jellysquid.mods.lithium.common.world;

import me.jellysquid.mods.lithium.common.util.Pos;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import java.util.function.BiFunction;

/**
 * Tests a single block for {@link net.minecraft.world.BlockView#raycast(RaycastContext)}. Remembers the last accessed
 * chunk, therefore instances must only be used for a single raycast.
 */
public class BlockHitFactory implements BiFunction<RaycastContext, BlockPos, BlockHitResult> {
    private final World world;
    private final boolean handleFluids;
    private final BiFunction<RaycastContext, BlockPos, BlockHitResult> unloadedChunkFactory;

    private int chunkX = Integer.MIN_VALUE;
    private int chunkZ = Integer.MIN_VALUE;
    private Chunk chunk;

    public BlockHitFactory(World world, boolean handleFluids, BiFunction<RaycastContext, BlockPos, BlockHitResult> unloadedChunkFactory) {
        this.world = world;
        this.handleFluids = handleFluids;
        this.unloadedChunkFactory = unloadedChunkFactory;
    }

    @Override
    public BlockHitResult apply(RaycastContext context, BlockPos pos) {
        BlockState state;
        if (this.world.isOutOfHeightLimit(pos.getY())) {
            state = Blocks.VOID_AIR.getDefaultState();
        } else {
            int chunkX = Pos.ChunkCoord.fromBlockCoord(pos.getX());
            int chunkZ = Pos.ChunkCoord.fromBlockCoord(pos.getZ());
            if (this.chunkX != chunkX || this.chunkZ != chunkZ) {
                //The second access keeps the chunk loaded, like the block access of the vanilla code
                this.chunk = WorldHelper.getLoadedChunk(this.world, chunkX, chunkZ) == null ? null : this.world.getChunk(chunkX, chunkZ);
                this.chunkX = chunkX;
                this.chunkZ = chunkZ;
            }
            if (this.chunk == null) {
                BlockHitResult result = this.unloadedChunkFactory.apply(context, pos);
                this.chunkX = Integer.MIN_VALUE; //the chunk might be loaded now
                return result;
            }
            state = this.chunk.getBlockState(pos);
        }

        //[VanillaCopy] BlockView#raycast(RaycastContext)
        Vec3d start = context.getStart();
        Vec3d end = context.getEnd();
        VoxelShape blockShape = context.getBlockShape(state, this.world, pos);
        BlockHitResult blockHit = this.world.raycastBlock(start, end, pos, blockShape, state);
        if (!this.handleFluids) {
            return blockHit;
        }

        VoxelShape fluidShape = context.getFluidShape(state.getFluidState(), this.world, pos);
        BlockHitResult fluidHit = fluidShape.raycast(start, end, pos);
        double blockDistance = blockHit == null ? Double.MAX_VALUE : start.squaredDistanceTo(blockHit.getPos());
        double fluidDistance = fluidHit == null ? Double.MAX_VALUE : start.squaredDistanceTo(fluidHit.getPos());
        return blockDistance <= fluidDistance ? blockHit : fluidHit;
    }
}
