package me.jellysquid.mods.lithium.e2e;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Pair;
import me.jellysquid.mods.lithium.e2e.mixin.EnderDragonFightAccessor;
import me.jellysquid.mods.lithium.e2e.mixin.FlowableFluidInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.HoglinSpecificSensorInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.PersistentProjectileEntityInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.PiglinSpecificSensorInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.ProjectileEntityInvoker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.SculkSensorBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SculkCatalystBlockEntity;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.TargetPredicate;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.sensor.HoglinSpecificSensor;
import net.minecraft.entity.ai.brain.sensor.TemptationsSensor;
import net.minecraft.entity.ai.brain.task.CompositeTask;
import net.minecraft.entity.ai.brain.task.LongJumpTask;
import net.minecraft.entity.ai.brain.task.Task;
import net.minecraft.entity.ai.goal.StepAndDestroyBlockGoal;
import net.minecraft.entity.boss.dragon.EnderDragonFight;
import net.minecraft.entity.mob.HoglinEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.GoatEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.recipe.Ingredient;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.tag.BlockTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.intprovider.UniformIntProvider;
import net.minecraft.util.math.random.Random;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.BlockLocating;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.PortalForcer;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.event.BlockPositionSource;
import net.minecraft.world.event.GameEvent;
import net.minecraft.world.event.PositionSource;
import net.minecraft.world.event.listener.GameEventListener;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestTypes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static me.jellysquid.mods.lithium.e2e.TestContext.*;

/**
 * Scenarios for optimizations that must not change the behavior.
 */
public class OptimizationScenarios {
    public static void register(Map<String, Consumer<TestContext>> parallel, Map<String, Consumer<TestContext>> exclusive) {
        parallel.put("fluid_flow_directions", OptimizationScenarios::fluidFlowDirections);
        parallel.put("raycasts_and_explosion_exposure", OptimizationScenarios::raycasts);
        parallel.put("turtle_egg_and_repellent_search", OptimizationScenarios::blockSearch);
        parallel.put("searches_in_loading_chunks", OptimizationScenarios::loadingChunks);
        parallel.put("closest_tempting_player", OptimizationScenarios::temptingPlayer);
        parallel.put("baby_and_adult_sensors", OptimizationScenarios::babySensors);
        parallel.put("villager_and_nitwit_job_search", OptimizationScenarios::jobSearch);
        parallel.put("long_jump_target_choice", OptimizationScenarios::longJumpTargets);
        parallel.put("composite_tasks_and_expiring_memories", OptimizationScenarios::brainTasks);
        parallel.put("sculk_catalyst_after_idling", OptimizationScenarios::sculkCatalyst);
        parallel.put("sculk_sensor_and_shrieker_after_idling", OptimizationScenarios::sculkSensor);
        parallel.put("game_event_listeners", OptimizationScenarios::gameEventListeners);
        parallel.put("sculk_sensor_in_reloaded_chunk", OptimizationScenarios::sculkSensorInReloadedChunk);
        parallel.put("end_portal_pattern", OptimizationScenarios::endPortalPattern);
        parallel.put("projectile_entity_collisions", OptimizationScenarios::projectileCollisions);
        parallel.put("projectiles_hit_entity_behind_items", OptimizationScenarios::projectilesBehindItems);
        parallel.put("block_entities_tick_in_ticking_chunks_only", OptimizationScenarios::tickingChunks);
        exclusive.put("nether_portal_search", OptimizationScenarios::portalSearch);
    }

    static BlockState[] fluidTerrain() {
        return new BlockState[]{
                Blocks.STONE.getDefaultState(),
                Blocks.WATER.getDefaultState(),
                Blocks.WATER.getDefaultState().with(Properties.LEVEL_15, 3),
                Blocks.WATER.getDefaultState().with(Properties.LEVEL_15, 8),
                Blocks.LAVA.getDefaultState(),
                Blocks.LAVA.getDefaultState().with(Properties.LEVEL_15, 2),
                Blocks.STONE_SLAB.getDefaultState(),
                Blocks.STONE_SLAB.getDefaultState().with(SlabBlock.WATERLOGGED, true),
                Blocks.STONE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST),
                Blocks.STONE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH).with(StairsBlock.WATERLOGGED, true),
                Blocks.OAK_FENCE.getDefaultState(),
                Blocks.OAK_DOOR.getDefaultState(),
                Blocks.OAK_SIGN.getDefaultState(),
                Blocks.GRASS.getDefaultState(),
                Blocks.KELP.getDefaultState(),
        };
    }

    static void fill(TestContext c, Random random, int size, int height, float density, BlockState[] states) {
        for (BlockPos pos : BlockPos.iterate(c.origin, c.pos(size - 1, height - 1, size - 1))) {
            c.world.setBlockState(pos, random.nextFloat() < density ? states[random.nextInt(states.length)] : Blocks.AIR.getDefaultState(), 2 | 16);
        }
    }

    private static void clear(TestContext c, int size, int height) {
        fill(c, Random.create(0), size, height, 0, null);
    }

    private static void fluidFlowDirections(TestContext c) {
        Random random = Random.create(4);
        c.at(1, () -> {
            int size = 24;
            int withChoice = 0;
            for (float density : new float[]{0.05F, 0.2F, 0.35F, 0.5F}) {
                fill(c, random, size, 3, density, fluidTerrain());
                for (BlockPos pos : BlockPos.iterate(c.pos(0, 0, 0), c.pos(size - 1, 2, size - 1))) {
                    //Most holes are below the lowest layer, so close them in the higher layers
                    if (pos.getY() == c.origin.getY() && random.nextInt(12) != 0) {
                        c.world.setBlockState(pos, Blocks.STONE.getDefaultState(), 2 | 16);
                    }
                }
                for (int i = 0; i < 4000; i++) {
                    BlockPos pos = c.pos(random.nextInt(size), random.nextInt(3), random.nextInt(size));
                    BlockState state = c.world.getBlockState(pos);
                    for (FlowableFluid fluid : List.of(Fluids.WATER, Fluids.LAVA)) {
                        Map<Direction, FluidState> expected = VanillaCopies.getSpread(c.world, fluid, pos, state);
                        assertEquals(expected, ((FlowableFluidInvoker) fluid).invokeGetSpread(c.world, pos, state), "Spread of " + fluid + " in " + state + " at " + pos);
                        withChoice += expected.size() < VanillaCopies.countPassableDirections(c.world, fluid, pos, state) ? 1 : 0;
                    }
                }
            }
            assertTrue(withChoice > 1000, "Only " + withChoice + " positions where a closer hole excludes directions");
            clear(c, size, 3);
        });
    }

    static BlockState[] raycastTerrain() {
        return new BlockState[]{
                Blocks.STONE.getDefaultState(),
                Blocks.GLASS.getDefaultState(),
                Blocks.WATER.getDefaultState(),
                Blocks.LAVA.getDefaultState().with(Properties.LEVEL_15, 4),
                Blocks.STONE_SLAB.getDefaultState().with(SlabBlock.WATERLOGGED, true),
                Blocks.STONE_STAIRS.getDefaultState(),
                Blocks.COBBLESTONE_WALL.getDefaultState(),
                Blocks.OAK_FENCE.getDefaultState(),
                Blocks.CAULDRON.getDefaultState(),
                Blocks.HOPPER.getDefaultState(),
                Blocks.BREWING_STAND.getDefaultState(),
                Blocks.GRASS.getDefaultState(),
                Blocks.SCAFFOLDING.getDefaultState(),
                Blocks.POWDER_SNOW.getDefaultState(),
        };
    }

    private static Vec3d randomPos(TestContext c, Random random, double min, double max, double minY, double maxY) {
        double x = min + random.nextDouble() * (max - min);
        double y = minY + random.nextDouble() * (maxY - minY);
        double z = min + random.nextDouble() * (max - min);
        //Positions exactly at the sides of blocks are special cases
        return Vec3d.of(c.origin).add(random.nextInt(4) == 0 ? Math.rint(x) : x, random.nextInt(4) == 0 ? Math.rint(y) : y, random.nextInt(4) == 0 ? Math.rint(z) : z);
    }

    private static void raycasts(TestContext c) {
        Random random = Random.create(5);
        c.at(1, () -> {
            fill(c, random, 24, 12, 0.15F, raycastTerrain());
            PigEntity pig = c.spawn(EntityType.PIG, c.origin.getX() + 0.5, 100, c.origin.getZ() + 0.5);
            int hits = 0;
            for (int i = 0; i < 40000; i++) {
                pig.setSneaking(random.nextBoolean());
                Vec3d start = randomPos(c, random, -4, 28, -2, 14);
                Vec3d end = switch (random.nextInt(8)) {
                    case 0 -> start.add(0, random.nextDouble() * 30 - 15, 0);
                    case 1 -> start.add(random.nextDouble() * 30 - 15, 0, 0);
                    case 2 -> start;
                    default -> randomPos(c, random, -4, 28, -2, 14);
                };
                RaycastContext context = new RaycastContext(start, end,
                        RaycastContext.ShapeType.values()[random.nextInt(RaycastContext.ShapeType.values().length)],
                        RaycastContext.FluidHandling.values()[random.nextInt(RaycastContext.FluidHandling.values().length)], pig);
                BlockHitResult expected = VanillaCopies.raycast(c.world, context);
                assertEquals(describe(expected), describe(c.world.raycast(context)), "Raycast from " + start + " to " + end);
                hits += expected.getType() == BlockHitResult.Type.BLOCK ? 1 : 0;
            }
            assertTrue(hits > 5000, "Only " + hits + " raycasts hit a block");

            //Below the world
            Vec3d top = Vec3d.of(c.origin).add(2.5, 5, 2.5);
            Vec3d bottom = new Vec3d(top.x, c.world.getBottomY() - 20, top.z);
            RaycastContext vertical = new RaycastContext(bottom, top, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, pig);
            assertEquals(describe(VanillaCopies.raycast(c.world, vertical)), describe(c.world.raycast(vertical)), "Raycast from the void");

            int partial = 0;
            for (EntityType<?> type : List.of(EntityType.PIG, EntityType.ITEM, EntityType.TNT, EntityType.GHAST, EntityType.ARMOR_STAND, EntityType.WITHER)) {
                Entity entity = type.create(c.world);
                for (int i = 0; i < 1500; i++) {
                    Vec3d position = randomPos(c, random, 0, 24, 0, 12);
                    entity.refreshPositionAndAngles(position.x, position.y, position.z, 0, 0);
                    Vec3d source = i % 50 == 0 ? position : position.add(random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6);
                    float expected = VanillaCopies.getExposure(c.world, source, entity);
                    assertEquals(expected, Explosion.getExposure(source, entity), "Exposure of " + type + " at " + position + " to " + source);
                    partial += expected > 0 && expected < 1 ? 1 : 0;
                }
            }
            assertTrue(partial > 1000, "Only " + partial + " partially covered entities");

            pig.setSneaking(false);
            assertTrue(!ShapeContext.of(pig).isDescending(), "Standing entities are not descending");
            pig.setSneaking(true);
            assertTrue(ShapeContext.of(pig).isDescending(), "Sneaking entities are descending");
            pig.discard();
            clear(c, 24, 12);
        });
    }

    static String describe(BlockHitResult hit) {
        return hit.getType() + " " + hit.getPos() + " " + hit.getBlockPos().toShortString() + " " + hit.getSide() + " " + hit.isInsideBlock();
    }

    static class TurtleEggGoal extends StepAndDestroyBlockGoal {
        TurtleEggGoal(PathAwareEntity mob) {
            super(Blocks.TURTLE_EGG, mob, 1.0, 3);
        }

        BlockPos search() {
            this.targetPos = BlockPos.ORIGIN;
            this.cooldown = 0;
            return this.canStart() ? this.targetPos.toImmutable() : null;
        }

        BlockPos vanillaSearch() {
            return this.findTargetPos() ? this.targetPos.toImmutable() : null;
        }
    }

    private static void blockSearch(TestContext c) {
        Random random = Random.create(6);
        c.at(1, () -> {
            ZombieEntity zombie = c.spawn(EntityType.ZOMBIE, c.origin.getX(), 100, c.origin.getZ());
            PiglinEntity piglin = c.spawn(EntityType.PIGLIN, c.origin.getX(), 100, c.origin.getZ());
            HoglinEntity hoglin = c.spawn(EntityType.HOGLIN, c.origin.getX(), 100, c.origin.getZ());
            HoglinSpecificSensorInvoker hoglinSensor = (HoglinSpecificSensorInvoker) new HoglinSpecificSensor();
            TurtleEggGoal goal = new TurtleEggGoal(zombie);
            BlockState[] states = {Blocks.TURTLE_EGG.getDefaultState(), Blocks.SOUL_TORCH.getDefaultState(), Blocks.WARPED_FUNGUS.getDefaultState(), Blocks.SOUL_CAMPFIRE.getDefaultState().with(CampfireBlock.LIT, false), Blocks.SOUL_CAMPFIRE.getDefaultState()};
            int eggs = 0;
            int repellents = 0;
            for (int blocks : new int[]{0, 3, 12, 60}) {
                for (int i = 0; i < blocks; i++) {
                    BlockPos pos = c.pos(random.nextInt(32) - 8, random.nextInt(16), random.nextInt(32) - 8);
                    //The egg must have air above, and be on top of the block for the walk target
                    c.world.setBlockState(pos, states[random.nextInt(states.length)], 2 | 16);
                }
                for (int i = 0; i < 250; i++) {
                    BlockPos pos = i % 25 == 0 ? new BlockPos(c.origin.getX(), random.nextBoolean() ? c.world.getBottomY() - 2 : c.world.getTopY() + 1, c.origin.getZ()) : c.pos(random.nextInt(40) - 12, random.nextInt(18) - 1, random.nextInt(40) - 12);
                    for (Entity entity : List.of(zombie, piglin, hoglin)) {
                        entity.refreshPositionAndAngles(pos, 0, 0);
                    }
                    BlockPos expectedEgg = goal.vanillaSearch();
                    assertEquals(expectedEgg, goal.search(), "Turtle egg found from " + pos);
                    eggs += expectedEgg != null ? 1 : 0;

                    Optional<BlockPos> expectedPiglinRepellent = BlockPos.findClosest(pos, 8, 4, repellent -> {
                        BlockState state = c.world.getBlockState(repellent);
                        return state.isIn(BlockTags.PIGLIN_REPELLENTS) && (!state.isOf(Blocks.SOUL_CAMPFIRE) || CampfireBlock.isLitCampfire(state));
                    });
                    assertEquals(expectedPiglinRepellent, PiglinSpecificSensorInvoker.invokeFindPiglinRepellent(c.world, piglin), "Piglin repellent found from " + pos);
                    assertEquals(BlockPos.findClosest(pos, 8, 4, repellent -> c.world.getBlockState(repellent).isIn(BlockTags.HOGLIN_REPELLENTS)), hoglinSensor.invokeFindNearestWarpedFungus(c.world, hoglin), "Hoglin repellent found from " + pos);
                    repellents += expectedPiglinRepellent.isPresent() ? 1 : 0;
                }
            }
            assertTrue(eggs > 50 && repellents > 50, "Only found " + eggs + " eggs and " + repellents + " repellents");
            List.of(zombie, piglin, hoglin).forEach(Entity::discard);
            for (BlockPos pos : BlockPos.iterate(c.pos(-8, 0, -8), c.pos(24, 16, 24))) {
                c.world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2 | 16);
            }
        });
    }

    /**
     * Vanilla waits for chunks that are being loaded. ServerCore prevents that, which must keep working.
     */
    private static void loadingChunks(TestContext c) {
        c.at(1, () -> {
            ZombieEntity zombie = EntityType.ZOMBIE.create(c.world);
            PigEntity pig = EntityType.PIG.create(c.world);
            TurtleEggGoal goal = new TurtleEggGoal(zombie);
            Map<String, Consumer<Vec3d>> searches = ImmutableMap.of(
                    "turtle egg search", center -> {
                        zombie.refreshPositionAndAngles(center.x, center.y, center.z, 0, 0);
                        assertEquals(null, goal.search(), "Turtle egg in a new chunk");
                    },
                    "raycast", center -> assertEquals(BlockHitResult.Type.MISS, c.world.raycast(new RaycastContext(center, center.add(4, 2, 3), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, pig)).getType(), "Raycast in the air"),
                    "explosion exposure", center -> {
                        pig.refreshPositionAndAngles(center.x, center.y, center.z, 0, 0);
                        assertEquals(1.0F, Explosion.getExposure(center.add(4, 2, 3), pig), "Exposure in the air");
                    }
            );
            boolean waits = !FabricLoader.getInstance().isModLoaded("servercore");
            int offset = 6000;
            for (Map.Entry<String, Consumer<Vec3d>> search : searches.entrySet()) {
                BlockPos center = c.pos(offset, 0, 0).withY(c.world.getTopY() - 30);
                ChunkPos chunkPos = new ChunkPos(center);
                ServerChunkManager chunkManager = c.world.getChunkManager();
                chunkManager.addTicket(ChunkTicketType.FORCED, chunkPos, 0, chunkPos);
                //Updates the chunk levels, which starts loading the chunk
                chunkManager.getChunk(chunkPos.x + 40, chunkPos.z, ChunkStatus.EMPTY, true);
                assertTrue(chunkManager.isChunkLoaded(chunkPos.x, chunkPos.z), "The chunk is not being loaded");
                assertTrue(chunkManager.getWorldChunk(chunkPos.x, chunkPos.z) == null, "The chunk is already loaded");

                search.getValue().accept(Vec3d.ofCenter(center));

                assertEquals(waits, chunkManager.getWorldChunk(chunkPos.x, chunkPos.z) != null, "Whether the " + search.getKey() + " waited for the chunk");
                chunkManager.removeTicket(ChunkTicketType.FORCED, chunkPos, 0, chunkPos);
                offset += 1600;
            }
        });
    }

    private static void temptingPlayer(TestContext c) {
        Random random = Random.create(7);
        TemptationsSensor sensor = new TemptationsSensor(Ingredient.ofItems(Items.WHEAT));
        TargetPredicate predicate = TargetPredicate.createNonAttackable().setBaseMaxDistance(10.0).ignoreVisibility();
        c.at(1, () -> {
            GoatEntity goat = c.spawn(EntityType.GOAT, c.origin.getX() + 8.5, 0, c.origin.getZ() + 8.5);
            List<ServerPlayerEntity> players = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                ServerPlayerEntity player = new ServerPlayerEntity(c.world.getServer(), c.world, new GameProfile(UUID.randomUUID(), "e2e" + i), null);
                players.add(player);
                c.world.getPlayers().add(player);
            }
            try {
                int tempted = 0;
                for (int i = 0; i < 300; i++) {
                    for (ServerPlayerEntity player : players) {
                        player.setPosition(goat.getX() + random.nextInt(25) - 12, random.nextInt(3), goat.getZ() + random.nextInt(9) - 4);
                        player.getInventory().clear();
                        player.getInventory().setStack(random.nextBoolean() ? 0 : 40, new ItemStack(random.nextBoolean() ? Items.WHEAT : Items.STONE));
                    }
                    ServerPlayerEntity expected = c.world.getPlayers().stream()
                            .filter(player -> !player.isSpectator() && predicate.test(goat, player) && goat.isInRange(player, 10.0))
                            .filter(player -> player.getMainHandStack().isOf(Items.WHEAT) || player.getOffHandStack().isOf(Items.WHEAT))
                            .min(Comparator.comparingDouble(goat::squaredDistanceTo)).orElse(null);
                    for (int tick = 0; tick < 20; tick++) {
                        sensor.tick(c.world, goat);
                    }
                    assertEquals(expected, goat.getBrain().getOptionalMemory(MemoryModuleType.TEMPTING_PLAYER).orElse(null), "Tempting player " + i);
                    tempted += expected != null ? 1 : 0;
                }
                assertTrue(tempted > 50 && tempted < 300, "Tempted " + tempted + " times");
            } finally {
                c.world.getPlayers().removeAll(players);
                goat.discard();
            }
        });
    }

    private static void floor(TestContext c, int size) {
        for (BlockPos pos : BlockPos.iterate(c.pos(0, 0, 0), c.pos(size - 1, 0, size - 1))) {
            c.set(pos, Blocks.STONE.getDefaultState());
        }
    }

    private static void babySensors(TestContext c) {
        floor(c, 16);
        c.at(2, () -> {
            GoatEntity adultGoat = c.spawn(EntityType.GOAT, c.origin.getX() + 4.5, 1, c.origin.getZ() + 4.5);
            GoatEntity babyGoat = c.spawn(EntityType.GOAT, c.origin.getX() + 7.5, 1, c.origin.getZ() + 4.5);
            babyGoat.setBaby(true);
            VillagerEntity adultVillager = c.spawn(EntityType.VILLAGER, c.origin.getX() + 4.5, 1, c.origin.getZ() + 9.5);
            VillagerEntity babyVillager = c.spawn(EntityType.VILLAGER, c.origin.getX() + 7.5, 1, c.origin.getZ() + 9.5);
            VillagerEntity otherBabyVillager = c.spawn(EntityType.VILLAGER, c.origin.getX() + 9.5, 1, c.origin.getZ() + 9.5);
            babyVillager.setBaby(true);
            otherBabyVillager.setBaby(true);
            babyVillager.reinitializeBrain(c.world);
            otherBabyVillager.reinitializeBrain(c.world);
            c.at(62, () -> {
                assertEquals(Optional.of(adultGoat), babyGoat.getBrain().getOptionalMemory(MemoryModuleType.NEAREST_VISIBLE_ADULT), "Adult seen by baby goat");
                assertEquals(Optional.of(List.of(otherBabyVillager)), babyVillager.getBrain().getOptionalMemory(MemoryModuleType.VISIBLE_VILLAGER_BABIES), "Babies seen by baby villager");
                adultGoat.setBaby(true);
                babyGoat.setBaby(false);
            });
            c.at(122, () -> {
                assertEquals(Optional.of(babyGoat), adultGoat.getBrain().getOptionalMemory(MemoryModuleType.NEAREST_VISIBLE_ADULT), "Adult seen by goat that became a baby");
                assertEquals(Optional.empty(), babyGoat.getBrain().getOptionalMemory(MemoryModuleType.NEAREST_VISIBLE_ADULT), "Adult seen by goat that grew up");
                List.of(adultGoat, babyGoat, adultVillager, babyVillager, otherBabyVillager).forEach(Entity::discard);
            });
        });
        c.at(123, () -> {
        });
    }

    private static void jobSearch(TestContext c) {
        floor(c, 8);
        c.at(2, () -> {
            VillagerEntity villager = c.spawn(EntityType.VILLAGER, c.origin.getX() + 2.5, 1, c.origin.getZ() + 2.5);
            VillagerEntity nitwit = c.spawn(EntityType.VILLAGER, c.origin.getX() + 4.5, 1, c.origin.getZ() + 2.5);
            nitwit.setVillagerData(nitwit.getVillagerData().withProfession(VillagerProfession.NITWIT));
            nitwit.reinitializeBrain(c.world);
            c.set(c.pos(3, 1, 5), Blocks.COMPOSTER.getDefaultState());
            c.set(c.pos(5, 1, 5), Blocks.COMPOSTER.getDefaultState());
            boolean[] foundJob = new boolean[1];
            for (int tick = 3; tick < 400; tick++) {
                c.at(tick, () -> {
                    foundJob[0] |= villager.getBrain().hasMemoryModule(MemoryModuleType.POTENTIAL_JOB_SITE) || villager.getBrain().hasMemoryModule(MemoryModuleType.JOB_SITE);
                    assertTrue(!nitwit.getBrain().hasMemoryModule(MemoryModuleType.POTENTIAL_JOB_SITE) && !nitwit.getBrain().hasMemoryModule(MemoryModuleType.JOB_SITE), "Nitwit found a job site");
                });
            }
            c.at(400, () -> {
                assertTrue(foundJob[0], "Villager did not find a job site");
                villager.discard();
                nitwit.discard();
            });
        });
        c.at(401, () -> {
        });
    }

    static class TestLongJumpTask extends LongJumpTask<GoatEntity> {
        TestLongJumpTask() {
            super(UniformIntProvider.create(600, 1200), 5, 5, 1.5F, goat -> SoundEvents.ENTITY_GOAT_LONG_JUMP);
        }

        void collectTargets(ServerWorld world, GoatEntity goat) {
            this.run(world, goat, world.getTime());
        }

        LongJumpTask.Target chooseTarget(ServerWorld world) {
            return this.getTarget(world).orElse(null);
        }

        int remainingTargets() {
            return this.targets.size();
        }
    }

    private static void longJumpTargets(TestContext c) {
        c.at(1, () -> {
            GoatEntity goat = c.spawn(EntityType.GOAT, c.origin.getX() + 8.5, 3, c.origin.getZ() + 8.5);
            TestLongJumpTask task = new TestLongJumpTask();
            BlockPos center = goat.getBlockPos();

            Set<BlockPos> expected = new HashSet<>();
            BlockPos.iterate(center.add(-5, -5, -5), center.add(5, 5, 5)).forEach(pos -> expected.add(pos.toImmutable()));
            expected.remove(center);
            task.collectTargets(c.world, goat);
            Set<BlockPos> chosen = new HashSet<>();
            while (task.remainingTargets() > 0) {
                LongJumpTask.Target target = task.chooseTarget(c.world);
                assertTrue(chosen.add(target.getPos()), "Duplicate target");
                assertEquals((int) center.getSquaredDistance(target.getPos()), target.getWeight().getValue(), "Weight");
            }
            assertEquals(expected, chosen, "Jump targets");

            //The probability of a target is proportional to its squared distance, also for later choices
            int buckets = 6;
            double[] weights = new double[buckets];
            double totalWeight = 0;
            for (BlockPos pos : expected) {
                double distanceSq = center.getSquaredDistance(pos);
                weights[(int) distanceSq * buckets / 76] += distanceSq;
                totalWeight += distanceSq;
            }
            int samples = 0;
            int[] counts = new int[buckets];
            int positiveX = 0;
            int differentX = 0;
            for (int i = 0; i < 1500; i++) {
                task.collectTargets(c.world, goat);
                for (int choice = 0; choice < 4; choice++) {
                    BlockPos pos = task.chooseTarget(c.world).getPos();
                    counts[(int) center.getSquaredDistance(pos) * buckets / 76]++;
                    positiveX += pos.getX() > center.getX() ? 1 : 0;
                    differentX += pos.getX() != center.getX() ? 1 : 0;
                    samples++;
                }
            }
            for (int i = 0; i < buckets; i++) {
                assertProbability(counts[i], samples, weights[i] / totalWeight, "Targets in distance group " + i);
            }
            assertProbability(positiveX, differentX, 0.5, "Targets in positive x direction");
            goat.discard();
        });
    }

    private static void assertProbability(int count, int samples, double probability, String message) {
        double deviation = Math.sqrt(samples * probability * (1 - probability));
        assertTrue(Math.abs(count - samples * probability) < 6 * deviation, message + ": " + count + " of " + samples + " with probability " + probability);
    }

    private static class RecordingTask extends Task<PigEntity> {
        private final List<String> log;
        private final String name;
        private final boolean canStart;

        RecordingTask(List<String> log, String name, boolean canStart) {
            super(ImmutableMap.of());
            this.log = log;
            this.name = name;
            this.canStart = canStart;
        }

        @Override
        protected boolean shouldRun(ServerWorld world, PigEntity entity) {
            this.log.add("try " + this.name);
            return this.canStart;
        }

        @Override
        public boolean shouldKeepRunning(ServerWorld world, PigEntity entity, long time) {
            return true;
        }

        @Override
        protected void run(ServerWorld world, PigEntity entity, long time) {
            this.log.add("run " + this.name);
        }
    }

    private static void brainTasks(TestContext c) {
        c.at(1, () -> {
            PigEntity pig = c.spawn(EntityType.PIG, c.origin.getX() + 0.5, 3, c.origin.getZ() + 0.5);
            for (CompositeTask.RunMode mode : CompositeTask.RunMode.values()) {
                List<String> log = new ArrayList<>();
                RecordingTask second = new RecordingTask(log, "b", true);
                CompositeTask<PigEntity> task = new CompositeTask<>(ImmutableMap.of(), ImmutableSet.of(), CompositeTask.Order.ORDERED, mode, ImmutableList.of(
                        Pair.of(new RecordingTask(log, "a", false), 1), Pair.of(second, 1), Pair.of(new RecordingTask(log, "c", true), 1)));
                assertTrue(task.tryStarting(c.world, pig, c.world.getTime()), "Composite task did not start");
                assertEquals(mode == CompositeTask.RunMode.RUN_ONE ? "[try a, try b, run b]" : "[try a, try b, run b, try c, run c]", log.toString(), "Tasks of " + mode);
                task.stop(c.world, pig, c.world.getTime());
                assertEquals(Task.Status.STOPPED, second.getStatus(), "Status after stopping");

                //Tasks that are already running are not started again
                log.clear();
                second.tryStarting(c.world, pig, c.world.getTime());
                log.clear();
                task.tryStarting(c.world, pig, c.world.getTime());
                assertEquals("[try a, try c, run c]", log.toString(), "Tasks of " + mode + " with running task");
            }

            Brain<PigEntity> brain = new Brain<>(ImmutableList.of(MemoryModuleType.LONG_JUMP_COOLING_DOWN, MemoryModuleType.WALK_TARGET, MemoryModuleType.TOUCH_COOLDOWN, MemoryModuleType.LIKED_PLAYER), ImmutableList.of(), ImmutableList.of(), () -> null);
            brain.remember(MemoryModuleType.LONG_JUMP_COOLING_DOWN, 5, 3L);
            UUID uuid = UUID.randomUUID();
            brain.remember(MemoryModuleType.LIKED_PLAYER, uuid);
            for (int tick = 1; tick <= 6; tick++) {
                brain.tick(c.world, pig);
                assertEquals(tick <= 3, brain.hasMemoryModule(MemoryModuleType.LONG_JUMP_COOLING_DOWN), "Expiring memory after tick " + tick);
                assertEquals(Optional.of(uuid), brain.getOptionalMemory(MemoryModuleType.LIKED_PLAYER), "Permanent memory");
            }
            pig.discard();
        });
    }

    private static void sculkCatalyst(TestContext c) {
        floor(c, 16);
        BlockPos catalyst = c.pos(8, 1, 8);
        c.set(catalyst, Blocks.SCULK_CATALYST.getDefaultState());
        c.at(60, () -> {
            for (int i = 0; i < 8; i++) {
                PigEntity pig = c.spawn(EntityType.PIG, c.origin.getX() + 5.5 + i % 4, 1, c.origin.getZ() + 5.5);
                pig.kill();
            }
            assertTrue(cursors(c, catalyst) > 0, "The catalyst did not notice the dying entities");
        });
        c.at(400, () -> {
            int sculk = 0;
            for (BlockPos pos : BlockPos.iterate(c.pos(0, 0, 0), c.pos(15, 1, 15))) {
                sculk += c.world.getBlockState(pos).isOf(Blocks.SCULK) || c.world.getBlockState(pos).isOf(Blocks.SCULK_VEIN) ? 1 : 0;
            }
            assertTrue(sculk > 0, "The charge did not spread");
            c.<SculkCatalystBlockEntity>blockEntity(catalyst).getSpreadManager().clearCursors();
        });
        c.at(440, () -> c.command("data merge block %d %d %d {cursors:[{pos:[I;%d,%d,%d],charge:20,decay_delay:1,update_delay:3}]}".formatted(
                catalyst.getX(), catalyst.getY(), catalyst.getZ(), catalyst.getX() + 5, 0, catalyst.getZ() + 5)));
        c.at(441, () -> {
            NbtCompound nbt = c.<BlockEntity>blockEntity(catalyst).createNbt();
            assertEquals(2, nbt.getList("cursors", 10).getCompound(0).getInt("update_delay"), "Update delay after one tick");
        });
        c.at(442, () -> {
            NbtCompound nbt = c.<BlockEntity>blockEntity(catalyst).createNbt();
            assertEquals(1, nbt.getList("cursors", 10).getCompound(0).getInt("update_delay"), "Update delay after two ticks");
        });
    }

    private static int cursors(TestContext c, BlockPos catalyst) {
        return c.<SculkCatalystBlockEntity>blockEntity(catalyst).getSpreadManager().getCursors().size();
    }

    private static void sculkSensor(TestContext c) {
        BlockPos sensor = c.pos(8, 1, 8);
        BlockPos shrieker = c.pos(8, 1, 30);
        c.set(sensor.down(), Blocks.STONE.getDefaultState());
        c.set(shrieker.down(), Blocks.STONE.getDefaultState());
        c.at(5, () -> {
            c.set(sensor, Blocks.SCULK_SENSOR.getDefaultState());
            c.set(shrieker, Blocks.SCULK_SHRIEKER.getDefaultState());
        });
        int start = 60;
        for (int distance = 1; distance <= 8; distance++) {
            int arrival = start + distance;
            BlockPos source = sensor.add(distance, 0, 0);
            c.at(start, () -> c.world.emitGameEvent(null, GameEvent.BLOCK_OPEN, source));
            //The game event is emitted before or after the block entities of the same tick are ticked, depending on the caller
            c.at(arrival - 1, () -> assertEquals(0, c.world.getBlockState(sensor).get(SculkSensorBlock.POWER), "Power before arrival"));
            int expectedPower = Math.max(1, 15 - (int) Math.floor(distance / 8.0 * 15.0));
            c.at(arrival + 1, () -> assertEquals(expectedPower, c.world.getBlockState(sensor).get(SculkSensorBlock.POWER), "Power after arrival"));
            start = arrival + 80;
        }

        //Vibrations that are read from nbt while the block entities are idle
        int nbtTime = start;
        c.at(nbtTime, () -> {
            for (BlockPos pos : List.of(sensor, shrieker)) {
                NbtCompound nbt = c.<BlockEntity>blockEntity(pos).createNbt();
                assertTrue(!nbt.getCompound("listener").contains("event"), "Unexpected vibration at " + pos);
                c.command("data merge block %d %d %d {listener:{event_delay:4,event_distance:4.0f,event:{game_event:\"minecraft:block_open\",distance:4.0f,pos:[%d.5d,1.5d,%d.5d]}}}"
                        .formatted(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 4, pos.getZ()));
                assertTrue(c.<BlockEntity>blockEntity(pos).createNbt().getCompound("listener").contains("event"), "Could not add vibration at " + pos);
            }
        });
        for (int delay = 1; delay <= 4; delay++) {
            int remaining = 4 - delay;
            c.at(nbtTime + delay, () -> {
                for (BlockPos pos : List.of(sensor, shrieker)) {
                    NbtCompound listener = c.<BlockEntity>blockEntity(pos).createNbt().getCompound("listener");
                    assertEquals(remaining, listener.getInt("event_delay"), "Remaining delay at " + pos);
                    assertEquals(remaining > 0, listener.contains("event"), "Vibration at " + pos);
                }
            });
        }
    }

    private static class RecordingListener implements GameEventListener {
        private final BlockPos pos;
        private final int range;
        private final boolean immediately;
        private int events;

        RecordingListener(BlockPos pos, int range, boolean immediately) {
            this.pos = pos;
            this.range = range;
            this.immediately = immediately;
        }

        @Override
        public boolean shouldListenImmediately() {
            return this.immediately;
        }

        @Override
        public PositionSource getPositionSource() {
            return new BlockPositionSource(this.pos);
        }

        @Override
        public int getRange() {
            return this.range;
        }

        @Override
        public boolean listen(ServerWorld world, GameEvent.Message event) {
            this.events++;
            return true;
        }
    }

    private static void gameEventListeners(TestContext c) {
        Random random = Random.create(8);
        List<RecordingListener> listeners = new ArrayList<>();
        int[][] expected = new int[1][];
        c.at(5, () -> {
            emitEvents(c, random, listeners);
            for (int i = 0; i < 60; i++) {
                BlockPos pos = c.pos(random.nextInt(48) - 16, random.nextInt(48) - 20, random.nextInt(48) - 16);
                RecordingListener listener = new RecordingListener(pos, 1 + random.nextInt(24), random.nextBoolean());
                c.world.getChunk(pos).getGameEventDispatcher(ChunkSectionPos.getSectionCoord(pos.getY())).addListener(listener);
                listeners.add(listener);
            }
            expected[0] = emitEvents(c, random, listeners);
        });
        //Other listeners are notified in the next tick
        c.at(7, () -> {
            assertEvents(expected[0], listeners);
            assertTrue(listeners.stream().filter(listener -> listener.events > 0).count() > 30, "Too few notified listeners");
            for (int i = 0; i < 40; i++) {
                RecordingListener listener = listeners.remove(random.nextInt(listeners.size()));
                c.world.getChunk(listener.pos).getGameEventDispatcher(ChunkSectionPos.getSectionCoord(listener.pos.getY())).removeListener(listener);
            }
            listeners.forEach(listener -> listener.events = 0);
            expected[0] = emitEvents(c, random, listeners);
        });
        c.at(9, () -> {
            assertEvents(expected[0], listeners);
            listeners.forEach(listener -> c.world.getChunk(listener.pos).getGameEventDispatcher(ChunkSectionPos.getSectionCoord(listener.pos.getY())).removeListener(listener));
        });
    }

    private static void assertEvents(int[] expected, List<RecordingListener> listeners) {
        for (int i = 0; i < listeners.size(); i++) {
            assertEquals(expected[i], listeners.get(i).events, "Number of events for the listener at " + listeners.get(i).pos + " with range " + listeners.get(i).range);
        }
    }

    /**
     * @return the number of events that each listener has to receive
     */
    private static int[] emitEvents(TestContext c, Random random, List<RecordingListener> listeners) {
        GameEvent[] events = {GameEvent.JUKEBOX_PLAY, GameEvent.SHRIEK, GameEvent.STEP};
        int[] expected = new int[listeners.size()];
        for (int i = 0; i < 200; i++) {
            GameEvent event = events[random.nextInt(events.length)];
            Vec3d pos = Vec3d.of(c.origin).add(random.nextDouble() * 48 - 16, random.nextDouble() * 48 - 20, random.nextDouble() * 48 - 16);
            BlockPos blockPos = new BlockPos(pos);
            c.world.emitGameEvent(null, event, pos);
            for (int j = 0; j < listeners.size(); j++) {
                RecordingListener listener = listeners.get(j);
                boolean inSearchedSection = true;
                for (Direction.Axis axis : Direction.Axis.values()) {
                    int section = ChunkSectionPos.getSectionCoord(listener.pos.getComponentAlongAxis(axis));
                    inSearchedSection &= section >= ChunkSectionPos.getSectionCoord(blockPos.getComponentAlongAxis(axis) - event.getRange())
                            && section <= ChunkSectionPos.getSectionCoord(blockPos.getComponentAlongAxis(axis) + event.getRange());
                }
                if (inSearchedSection && Vec3d.ofCenter(listener.pos).squaredDistanceTo(pos) <= listener.range * listener.range) {
                    expected[j]++;
                }
            }
        }
        return expected;
    }

    private static void sculkSensorInReloadedChunk(TestContext c) {
        BlockPos sensor = c.pos(4000, 1, 0).add(8, 0, 8);
        ChunkPos chunkPos = new ChunkPos(sensor);
        c.world.setChunkForced(chunkPos.x, chunkPos.z, true);
        c.at(20, () -> {
            c.set(sensor.down(), Blocks.STONE.getDefaultState());
            c.set(sensor, Blocks.SCULK_SENSOR.getDefaultState());
        });
        c.at(40, () -> c.world.setChunkForced(chunkPos.x, chunkPos.z, false));
        c.at(300, () -> {
            assertTrue(c.world.getChunkManager().getWorldChunk(chunkPos.x, chunkPos.z) == null, "The chunk was not unloaded");
            c.world.emitGameEvent(null, GameEvent.BLOCK_OPEN, sensor.add(3, 0, 0));
            c.world.setChunkForced(chunkPos.x, chunkPos.z, true);
        });
        c.at(360, () -> {
            assertEquals(0, c.world.getBlockState(sensor).get(SculkSensorBlock.POWER), "Power after reloading");
            c.world.emitGameEvent(null, GameEvent.BLOCK_OPEN, sensor.add(3, 0, 0));
        });
        c.at(365, () -> {
            assertTrue(c.world.getBlockState(sensor).get(SculkSensorBlock.POWER) > 0, "The reloaded sensor did not notice the event");
            c.world.setChunkForced(chunkPos.x, chunkPos.z, false);
        });
    }

    private static void endPortalPattern(TestContext c) {
        Random random = Random.create(9);
        BlockPattern vanilla = VanillaCopies.createEndPortalPattern();
        c.at(1, () -> {
            BlockPattern actual = ((EnderDragonFightAccessor) new EnderDragonFight(c.world, 0, new NbtCompound())).getEndPortalPattern();
            int found = 0;
            for (int i = 0; i < 48; i++) {
                Direction forwards = Direction.values()[random.nextInt(6)];
                Direction up;
                do {
                    up = Direction.values()[random.nextInt(6)];
                } while (up.getAxis() == forwards.getAxis());
                Vec3d right = Vec3d.of(forwards.getVector()).crossProduct(Vec3d.of(up.getVector()));
                BlockPos start = c.pos(8 + random.nextInt(4), 8, 8 + random.nextInt(4));
                List<BlockPos> portal = new ArrayList<>();
                for (int aisle = 0; aisle < VanillaCopies.END_PORTAL.length; aisle++) {
                    for (int row = 0; row < 7; row++) {
                        for (int column = 0; column < 7; column++) {
                            if (VanillaCopies.END_PORTAL[aisle][row].charAt(column) == '#') {
                                portal.add(start.offset(forwards, aisle).offset(up, -row).add((int) right.x * column, (int) right.y * column, (int) right.z * column));
                            }
                        }
                    }
                }
                if (i % 3 == 1) {
                    portal.remove(random.nextInt(portal.size()));
                }
                portal.forEach(pos -> c.world.setBlockState(pos, Blocks.BEDROCK.getDefaultState(), 2 | 16));
                for (int j = 0; j < 12; j++) {
                    BlockPos pos = j == 0 ? portal.get(random.nextInt(portal.size())) : start.add(random.nextInt(25) - 12, random.nextInt(25) - 12, random.nextInt(25) - 12);
                    BlockPattern.Result expected = vanilla.searchAround(c.world, pos);
                    assertEquals(describe(expected), describe(actual.searchAround(c.world, pos)), "Portal found from " + pos);
                    found += expected != null ? 1 : 0;
                }
                portal.forEach(pos -> c.world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2 | 16));
            }
            assertTrue(found > 20, "Only found " + found + " portals");
        });
    }

    private static String describe(BlockPattern.Result result) {
        return result == null ? "none" : result.getFrontTopLeft().toShortString() + " " + result.getForwards() + " " + result.getUp();
    }

    private static void projectileCollisions(TestContext c) {
        Random random = Random.create(10);
        c.at(1, () -> {
            List<EntityType<?>> types = List.of(EntityType.PIG, EntityType.ITEM, EntityType.ARROW, EntityType.SNOWBALL, EntityType.FIREBALL, EntityType.SMALL_FIREBALL, EntityType.WITHER_SKULL,
                    EntityType.ARMOR_STAND, EntityType.BOAT, EntityType.MINECART, EntityType.END_CRYSTAL, EntityType.TNT, EntityType.EXPERIENCE_ORB, EntityType.SHULKER_BULLET, EntityType.ENDER_DRAGON, EntityType.FALLING_BLOCK, EntityType.AREA_EFFECT_CLOUD);
            Set<EntityType<?>> hitTypes = new HashSet<>();
            for (int i = 0; i < 40; i++) {
                List<Entity> entities = new ArrayList<>();
                for (int j = 0; j < 25; j++) {
                    EntityType<?> type = types.get(random.nextInt(types.size()));
                    if (type == EntityType.ENDER_DRAGON && i % 4 != 0) {
                        continue;
                    }
                    Entity entity = c.spawn(type, c.origin.getX() + 12 + random.nextDouble() * 10, 20 + random.nextDouble() * 10, c.origin.getZ() + 12 + random.nextDouble() * 10);
                    if (type == EntityType.ENDER_DRAGON) {
                        ((net.minecraft.entity.boss.dragon.EnderDragonEntity) entity).tickMovement();
                    }
                    entities.add(entity);
                }
                ArrowEntity arrow = c.spawn(EntityType.ARROW, c.origin.getX() + 16, 25, c.origin.getZ() + 16);
                entities.add(arrow);
                for (int j = 0; j < 100; j++) {
                    Vec3d start = Vec3d.of(c.origin).add(12 + random.nextDouble() * 10, 20 + random.nextDouble() * 10, 12 + random.nextDouble() * 10);
                    Vec3d velocity = new Vec3d(random.nextDouble() * 16 - 8, random.nextDouble() * 16 - 8, random.nextDouble() * 16 - 8);
                    arrow.setPosition(start);
                    arrow.setVelocity(velocity);
                    Vec3d end = start.add(velocity);
                    //The unknown predicate prevents optimizations
                    EntityHitResult expected = ProjectileUtil.getEntityCollision(c.world, arrow, start, end, arrow.getBoundingBox().stretch(velocity).expand(1.0), entity -> ((ProjectileEntityInvoker) arrow).invokeCanHit(entity));
                    EntityHitResult actual = ((PersistentProjectileEntityInvoker) arrow).invokeGetEntityCollision(start, end);
                    assertEquals(expected == null ? null : expected.getEntity(), actual == null ? null : actual.getEntity(), "Entity hit by arrow from " + start + " to " + end);
                    if (expected != null) {
                        hitTypes.add(expected.getEntity().getType());
                    }
                }
                entities.forEach(Entity::discard);
            }
            assertTrue(hitTypes.size() >= 10 && !hitTypes.contains(EntityType.ITEM) && hitTypes.contains(EntityType.ENDER_DRAGON), "Hit entity types: " + hitTypes);
        });
    }

    private static void projectilesBehindItems(TestContext c) {
        floor(c, 16);
        List<EntityType<? extends ProjectileEntity>> types = List.of(EntityType.ARROW, EntityType.SNOWBALL, EntityType.SMALL_FIREBALL, EntityType.TRIDENT, EntityType.WITHER_SKULL);
        for (int i = 0; i < types.size(); i++) {
            EntityType<? extends ProjectileEntity> type = types.get(i);
            double z = c.origin.getZ() + 1.5 + 3 * i;
            c.at(2, () -> {
                PigEntity pig = c.spawn(EntityType.PIG, c.origin.getX() + 9.5, 1, z);
                pig.setAiDisabled(true);
                for (int j = 0; j < 20; j++) {
                    EntityType<?> obstacle = j % 2 == 0 ? EntityType.EXPERIENCE_ORB : EntityType.AREA_EFFECT_CLOUD;
                    c.spawn(obstacle, c.origin.getX() + 4 + j / 5.0, 1.2, z).setVelocity(Vec3d.ZERO);
                }
                ProjectileEntity projectile = c.spawn(type, c.origin.getX() + 1.5, 1.6, z);
                projectile.setVelocity(1.5, 0, 0);
                boolean[] hit = new boolean[1];
                for (int tick = 3; tick < 20; tick++) {
                    c.at(tick, () -> hit[0] |= pig.hurtTime > 0 || pig.isDead());
                }
                c.at(20, () -> {
                    assertTrue(hit[0], type + " did not hit the entity");
                    pig.discard();
                });
            });
        }
        c.at(21, () -> c.command("kill @e[type=minecraft:area_effect_cloud]"));
    }

    private static void tickingChunks(TestContext c) {
        ChunkPos center = new ChunkPos(c.pos(-4000, 0, 0));
        c.world.setChunkForced(center.x, center.z, true);
        List<BlockPos> furnaces = new ArrayList<>();
        c.at(20, () -> {
            for (int i = 0; i < 60; i++) {
                //Alternate between some of the chunks, but also place several block entities in the same chunk in a row
                int chunkOffset = (i < 30 ? i : i / 5) % 5;
                BlockPos pos = new BlockPos(center.getStartX() + chunkOffset * 16 + i % 16, 1 + i / 16, center.getStartZ() + 4);
                c.world.setBlockState(pos, Blocks.FURNACE.getDefaultState(), 2 | 16);
                NbtCompound nbt = new NbtCompound();
                nbt.putShort("BurnTime", (short) 1000);
                c.<BlockEntity>blockEntity(pos).readNbt(nbt);
                furnaces.add(pos);
            }
        });
        c.at(60, () -> {
            int ticking = 0;
            for (BlockPos pos : furnaces) {
                //Other mods delay when the chunks next to forced chunks start ticking
                boolean isTicking = c.world.shouldTickBlockPos(pos) && c.world.getWorldChunk(pos).getLevelType().isAfter(ChunkHolder.LevelType.TICKING);
                int burnTime = c.<BlockEntity>blockEntity(pos).createNbt().getShort("BurnTime");
                assertEquals(isTicking, burnTime < 1000, "Furnace ticked at " + pos);
                assertTrue(!isTicking || Math.abs(burnTime - 960) <= 1, "Burn time " + burnTime);
                ticking += isTicking ? 1 : 0;
            }
            assertTrue(ticking >= 12 && ticking < 60, ticking + " ticking furnaces");
            c.world.setChunkForced(center.x, center.z, false);
        });
    }

    private static void portalSearch(TestContext c) {
        Random random = Random.create(11);
        PortalForcer portalForcer = c.world.getPortalForcer();
        PointOfInterestStorage storage = c.world.getPointOfInterestStorage();
        List<BlockPos> portals = new ArrayList<>();
        c.at(1, () -> {
            for (int i = 0; i < 60; i++) {
                BlockPos pos = c.pos(random.nextInt(40) - 12, random.nextInt(60) - 20, random.nextInt(40) - 12);
                if (c.world.isAir(pos)) {
                    c.world.setBlockState(pos, Blocks.NETHER_PORTAL.getDefaultState().with(Properties.HORIZONTAL_AXIS, random.nextBoolean() ? Direction.Axis.X : Direction.Axis.Z), 2 | 16);
                    portals.add(pos);
                }
            }
        });
        c.at(5, () -> {
            int found = 0;
            for (int i = 0; i < 300; i++) {
                boolean isNether = i % 10 != 0;
                BlockPos pos = c.pos(random.nextInt(60) - 22, random.nextInt(80) - 30, random.nextInt(60) - 22);
                Optional<BlockPos> expected = storage.getInSquare(type -> type.matchesKey(PointOfInterestTypes.NETHER_PORTAL), pos, isNether ? 16 : 128, PointOfInterestStorage.OccupationStatus.ANY)
                        .sorted(Comparator.<net.minecraft.world.poi.PointOfInterest>comparingDouble(poi -> poi.getPos().getSquaredDistance(pos)).thenComparingInt(poi -> poi.getPos().getY()))
                        .findFirst().map(net.minecraft.world.poi.PointOfInterest::getPos);
                Optional<BlockLocating.Rectangle> actual = portalForcer.getPortalRect(pos, isNether, c.world.getWorldBorder());
                assertEquals(expected.isPresent(), actual.isPresent(), "Found a portal from " + pos);
                if (expected.isPresent()) {
                    BlockPos lowerLeft = actual.get().lowerLeft;
                    BlockState state = c.world.getBlockState(expected.get());
                    BlockLocating.Rectangle rectangle = BlockLocating.getLargestRectangle(expected.get(), state.get(Properties.HORIZONTAL_AXIS), 21, Direction.Axis.Y, 21, other -> c.world.getBlockState(other) == state);
                    assertEquals(rectangle.lowerLeft, lowerLeft, "Portal found from " + pos);
                    found++;
                }
            }
            assertTrue(found > 100, "Only found " + found + " portals");
            portals.forEach(pos -> c.world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2 | 16));
        });
    }
}
