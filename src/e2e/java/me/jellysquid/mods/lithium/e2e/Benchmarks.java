package me.jellysquid.mods.lithium.e2e;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import me.jellysquid.mods.lithium.e2e.mixin.EnderDragonFightAccessor;
import me.jellysquid.mods.lithium.e2e.mixin.FlowableFluidInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.PersistentProjectileEntityInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.PiglinSpecificSensorInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.WorldInvoker;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.brain.task.CompositeTask;
import net.minecraft.entity.ai.brain.task.Task;
import net.minecraft.entity.boss.dragon.EnderDragonFight;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.GoatEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.event.GameEvent;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestTypes;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Measures the CPU time of single operations. The result is the fastest of several rounds, because other programs on the
 * same machine slow down some of the rounds. Compare the output of runs with different Lithium versions.
 */
public class Benchmarks {
    private static final Logger LOGGER = LogManager.getLogger("lithium-e2e");
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    public static void register(Map<String, Consumer<TestContext>> exclusive) {
        //The first run warms up the JVM
        exclusive.put("benchmark_warmup", Benchmarks::run);
        exclusive.put("benchmarks", Benchmarks::run);
    }

    private static void measure(String name, Runnable operation) {
        long iterations = 1;
        while (time(operation, iterations) < 50_000_000L) {
            iterations *= 2;
        }
        for (int i = 0; i < 20; i++) {
            time(operation, iterations);
        }
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 20; i++) {
            best = Math.min(best, time(operation, iterations));
        }
        LOGGER.info("BENCH {} {} ns", name, String.format("%.1f", (double) best / iterations));
    }

    private static long time(Runnable operation, long iterations) {
        long start = THREADS.getCurrentThreadCpuTime();
        for (long i = 0; i < iterations; i++) {
            operation.run();
        }
        return THREADS.getCurrentThreadCpuTime() - start;
    }

    private static void set(ServerWorld world, BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.iterate(from, to)) {
            world.setBlockState(pos, block.getDefaultState(), 2 | 16);
        }
    }

    private static void run(TestContext c) {
        c.at(1, () -> {
            ServerWorld world = c.world;
            Random random = Random.create(1);
            BlockPos center = c.pos(8, 10, 8);
            PigEntity pig = c.spawn(EntityType.PIG, center.getX() + 0.5, 60, center.getZ() + 0.5);
            Vec3d start = Vec3d.ofCenter(center);

            //Fluids on a floor without holes, and with a hole
            set(world, c.pos(0, 9, 0), c.pos(16, 9, 16), Blocks.STONE);
            BlockState water = Blocks.WATER.getDefaultState();
            world.setBlockState(center, water, 2 | 16);
            measure("fluid_flow_no_hole", () -> ((FlowableFluidInvoker) Fluids.WATER).invokeGetSpread(world, center, water));
            world.setBlockState(center.add(3, -1, 1), Blocks.AIR.getDefaultState(), 2 | 16);
            measure("fluid_flow_hole", () -> ((FlowableFluidInvoker) Fluids.WATER).invokeGetSpread(world, center, water));
            world.setBlockState(center, Blocks.AIR.getDefaultState(), 2 | 16);
            set(world, c.pos(0, 9, 0), c.pos(16, 9, 16), Blocks.AIR);

            measure("turtle_egg_search_no_egg", new Runnable() {
                private final ZombieEntity zombie = createAt(EntityType.ZOMBIE, world, center);
                private final OptimizationScenarios.TurtleEggGoal goal = new OptimizationScenarios.TurtleEggGoal(this.zombie);

                @Override
                public void run() {
                    this.goal.search();
                }
            });
            PiglinEntity piglin = createAt(EntityType.PIGLIN, world, center);
            measure("repellent_search_no_repellent", () -> PiglinSpecificSensorInvoker.invokeFindPiglinRepellent(world, piglin));

            RaycastContext longRay = new RaycastContext(start, start.add(20, 7, 13), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, pig);
            measure("raycast_25_blocks_of_air", () -> world.raycast(longRay));

            OptimizationScenarios.fill(c, random, 24, 16, 0.3F, new BlockState[]{Blocks.STONE.getDefaultState(), Blocks.DIRT.getDefaultState(), Blocks.STONE_SLAB.getDefaultState()});
            Entity ghast = createAt(EntityType.GHAST, world, center);
            measure("explosion_exposure_ghast", () -> Explosion.getExposure(start.add(5, 3, 2), ghast));
            measure("explosion_exposure_pig", () -> Explosion.getExposure(start.add(5, 53, 2), pig));
            measure("explosion_block_collection", () -> new Explosion(world, null, null, null, start.x, start.y, start.z, 4, false, Explosion.DestructionType.BREAK).collectBlocksAndDamageEntities());
            OptimizationScenarios.fill(c, random, 24, 16, 0, null);

            GoatEntity goat = createAt(EntityType.GOAT, world, center);
            OptimizationScenarios.TestLongJumpTask jumpTask = new OptimizationScenarios.TestLongJumpTask();
            measure("long_jump_50_targets", () -> {
                jumpTask.collectTargets(world, goat);
                for (int i = 0; i < 50; i++) {
                    jumpTask.chooseTarget(world);
                }
            });

            CompositeTask<PigEntity> task = new CompositeTask<>(ImmutableMap.of(), ImmutableSet.of(), CompositeTask.Order.ORDERED, CompositeTask.RunMode.RUN_ONE, ImmutableList.of(
                    Pair.of(new NotStartingTask(), 1), Pair.of(new NotStartingTask(), 1), Pair.of(new NotStartingTask(), 1), Pair.of(new NotStartingTask(), 1)));
            measure("composite_task_start", () -> {
                task.tryStarting(world, pig, 0);
                task.stop(world, pig, 0);
            });

            EnderDragonFight fight = new EnderDragonFight(world, 0, new NbtCompound());
            BlockPattern pattern = ((EnderDragonFightAccessor) fight).getEndPortalPattern();
            measure("end_portal_search_no_portal", () -> pattern.searchAround(world, center));

            //400 arrows stuck in the same block
            List<Entity> arrows = new ArrayList<>();
            for (int i = 0; i < 400; i++) {
                arrows.add(c.spawn(EntityType.ARROW, start.x, start.y, start.z));
            }
            ArrowEntity arrow = (ArrowEntity) arrows.get(0);
            measure("arrow_collision_400_arrows", () -> ((PersistentProjectileEntityInvoker) arrow).invokeGetEntityCollision(start, start.add(1, 0, 0)));
            arrows.forEach(Entity::discard);
            ArrowEntity singleArrow = c.spawn(EntityType.ARROW, start.x, start.y, start.z);
            measure("arrow_collision_alone", () -> ((PersistentProjectileEntityInvoker) singleArrow).invokeGetEntityCollision(start, start.add(1, 0, 0)));
            singleArrow.discard();

            measure("game_event_no_listeners", () -> world.emitGameEvent(null, GameEvent.STEP, start));

            //One point close to the center and many others
            PointOfInterestStorage storage = world.getPointOfInterestStorage();
            List<BlockPos> portals = new ArrayList<>();
            portals.add(center.add(3, 1, 2));
            for (int i = 0; i < 300; i++) {
                portals.add(c.pos(random.nextInt(48) - 16, random.nextInt(60) - 20, random.nextInt(48) - 16));
            }
            portals.forEach(pos -> world.setBlockState(pos, Blocks.NETHER_PORTAL.getDefaultState(), 2 | 16));
            measure("poi_nearest_radius_48", () -> storage.getNearestPosition(type -> type.matchesKey(PointOfInterestTypes.NETHER_PORTAL), center, 48, PointOfInterestStorage.OccupationStatus.ANY));
            measure("poi_nearest_radius_48_no_match", () -> storage.getNearestPosition(type -> type.matchesKey(PointOfInterestTypes.LIBRARIAN), center, 48, PointOfInterestStorage.OccupationStatus.ANY));
            portals.forEach(pos -> world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2 | 16));
            pig.discard();

            set(world, c.pos(0, 20, 0), c.pos(15, 23, 15), Blocks.SCULK_SENSOR);
            set(world, c.pos(0, 25, 0), c.pos(15, 28, 15), Blocks.SCULK_CATALYST);
        });
        c.at(20, () -> {
            measure("tick_2048_idle_sculk_blocks", ((WorldInvoker) c.world)::invokeTickBlockEntities);
            measure("game_event_far_from_listeners", () -> c.world.emitGameEvent(null, GameEvent.STEP, Vec3d.of(c.pos(44, 0, 44))));
            set(c.world, c.pos(0, 20, 0), c.pos(15, 28, 15), Blocks.AIR);
            set(c.world, c.pos(0, 20, 0), c.pos(15, 27, 15), Blocks.BELL);
        });
        c.at(40, () -> {
            measure("tick_2048_bells", ((WorldInvoker) c.world)::invokeTickBlockEntities);
            set(c.world, c.pos(0, 20, 0), c.pos(15, 27, 15), Blocks.AIR);
        });
    }

    private static <T extends Entity> T createAt(EntityType<T> type, ServerWorld world, BlockPos pos) {
        T entity = type.create(world);
        entity.refreshPositionAndAngles(pos, 0, 0);
        return entity;
    }

    private static class NotStartingTask extends Task<PigEntity> {
        NotStartingTask() {
            super(ImmutableMap.of());
        }

        @Override
        protected boolean shouldRun(ServerWorld world, PigEntity entity) {
            return false;
        }
    }
}
