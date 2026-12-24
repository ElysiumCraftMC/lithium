package me.jellysquid.mods.lithium.e2e;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.serialization.Dynamic;
import me.jellysquid.mods.lithium.e2e.mixin.EntityInvoker;
import me.jellysquid.mods.lithium.e2e.mixin.EntityStaticInvoker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.*;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.ai.brain.Activity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.task.Task;
import net.minecraft.entity.ai.goal.FleeEntityGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.tag.FluidTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.world.BlockCollisionSpliterator;
import net.minecraft.world.border.WorldBorder;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static me.jellysquid.mods.lithium.e2e.TestContext.*;

/**
 * Scenarios for entity collisions and AI.
 */
public class EntityScenarios {
    public static void register(Map<String, Consumer<TestContext>> parallel, Map<String, Consumer<TestContext>> exclusive) {
        parallel.put("entity_movement_collisions", c -> movementCollisions(c, false));
        if (FabricLoader.getInstance().isModLoaded("lithium")) {
            parallel.put("collision_shape_added_by_other_mod_stops_entity", EntityScenarios::addedCollision);
            parallel.put("entity_movement_collisions_with_shape_added_by_other_mod", EntityScenarios::movementCollisionsWithAddedShape);
        }
        if (FabricLoader.getInstance().isModLoaded("minecells")) {
            exclusive.put("mine_cells_room_border_stops_entity", EntityScenarios::mineCellsBorder);
        }
        parallel.put("passengers_and_self_order", EntityScenarios::passengerOrder);
        parallel.put("mob_path_is_recalculated_after_passenger_dismounts", EntityScenarios::dismountNavigation);
        parallel.put("goal_added_after_spawn_finds_nearby_entities", c -> goalAddedAfterSpawn(c, EntityType.PIG));
        //Silverfish do not have any goals with a nearby entity tracker
        parallel.put("first_tracking_goal_added_after_spawn_finds_nearby_entities", c -> goalAddedAfterSpawn(c, EntityType.SILVERFISH));
        parallel.put("brain_task_changes_activity_while_starting_tasks", EntityScenarios::brainActivityChange);
        exclusive.put("entity_movement_collisions_near_world_border", c -> movementCollisions(c, true));
        exclusive.put("fluid_tag_reload_updates_loaded_chunks", EntityScenarios::fluidTagReload);
    }

    /**
     * Relevant with mixin.ai.nearby_entity_tracking=true: The tracker of the goal must also work when the goal is added after spawning.
     */
    private static void goalAddedAfterSpawn(TestContext c, EntityType<? extends PathAwareEntity> type) {
        for (BlockPos pos : BlockPos.iterate(c.pos(0, -1, 0), c.pos(15, -1, 15))) {
            c.set(pos, Blocks.STONE.getDefaultState());
        }
        PathAwareEntity mob = c.spawn(type, c.origin.getX() + 8.5, 0, c.origin.getZ() + 8.5);
        mob.setAiDisabled(true);
        List<FleeEntityGoal<HuskEntity>> goals = new ArrayList<>();
        MobEntity[] husks = new MobEntity[2];
        c.at(5, () -> {
            goals.add(new FleeEntityGoal<>(mob, HuskEntity.class, 6, 1, 1));
            goals.forEach(goal -> assertTrue(!canStart(mob, goal), "Goal started without husk"));
            husks[0] = c.spawn(EntityType.HUSK, c.origin.getX() + 6.5, 0, c.origin.getZ() + 8.5);
            husks[0].setAiDisabled(true);
        });
        c.at(10, () -> {
            goals.forEach(goal -> assertTrue(canStart(mob, goal), "Goal did not start with first husk"));
            goals.add(new FleeEntityGoal<>(mob, HuskEntity.class, 6, 1, 1));
            goals.forEach(goal -> assertTrue(canStart(mob, goal), "Goal added near the husk did not start"));
            husks[0].discard();
            goals.forEach(goal -> assertTrue(!canStart(mob, goal), "Goal started after removing the husk"));
            husks[1] = c.spawn(EntityType.HUSK, c.origin.getX() + 10.5, 0, c.origin.getZ() + 8.5);
            husks[1].setAiDisabled(true);
        });
        c.at(15, () -> {
            goals.forEach(goal -> assertTrue(canStart(mob, goal), "Goal did not start with second husk"));
            husks[1].discard();
            mob.discard();
        });
    }

    private static boolean canStart(PathAwareEntity mob, Goal goal) {
        assertTrue(!mob.isRemoved(), "Mob was removed");
        //Required for finding a path, but not updated without AI
        mob.setOnGround(true);
        //The goal uses random target positions
        for (int i = 0; i < 200; i++) {
            if (goal.canStart()) {
                return true;
            }
        }
        return false;
    }

    private static final BlockState[] SHAPES = {
            Blocks.STONE.getDefaultState(), Blocks.OAK_SLAB.getDefaultState(), Blocks.OAK_STAIRS.getDefaultState(),
            Blocks.OAK_STAIRS.getDefaultState().with(StairsBlock.HALF, BlockHalf.TOP).with(StairsBlock.FACING, Direction.EAST),
            Blocks.OAK_FENCE.getDefaultState(), Blocks.COBBLESTONE_WALL.getDefaultState(), Blocks.ANVIL.getDefaultState(),
            Blocks.CAULDRON.getDefaultState(), Blocks.HOPPER.getDefaultState(), Blocks.SHULKER_BOX.getDefaultState(),
            Blocks.WHITE_CARPET.getDefaultState(), Blocks.SNOW.getDefaultState().with(SnowBlock.LAYERS, 5), Blocks.SOUL_SAND.getDefaultState(),
            Blocks.CHEST.getDefaultState(), Blocks.LANTERN.getDefaultState(), Blocks.CACTUS.getDefaultState(), Blocks.HONEY_BLOCK.getDefaultState(),
            Blocks.PISTON.getDefaultState().with(PistonBlock.EXTENDED, true).with(PistonBlock.FACING, Direction.UP),
            Blocks.PISTON_HEAD.getDefaultState().with(PistonHeadBlock.FACING, Direction.UP), Blocks.FARMLAND.getDefaultState(),
            Blocks.IRON_TRAPDOOR.getDefaultState(), Blocks.BAMBOO.getDefaultState()
    };
    private static final double[] OFFSETS = {0, 0, 0, 1e-7, -1e-7, 5e-8, -5e-8, 2e-7, -2e-7, 1e-9, 0.01, -0.01};

    /**
     * Compares the movement of entities in a random environment to vanilla.
     */
    private static void movementCollisions(TestContext c, boolean nearBorder) {
        movementCollisions(c, nearBorder, false);
    }

    private static void movementCollisionsWithAddedShape(TestContext c) {
        movementCollisions(c, false, true);
    }

    private static void movementCollisions(TestContext c, boolean nearBorder, boolean addShape) {
        Random random = Random.create(nearBorder ? 5 : 4);
        for (BlockPos pos : BlockPos.iterate(c.pos(0, 0, 0), c.pos(15, 8, 15))) {
            if (random.nextInt(3) == 0) {
                c.world.setBlockState(pos, SHAPES[random.nextInt(SHAPES.length)], 2 | 16);
            }
        }
        for (int i = 0; i < 30; i++) {
            EntityType<? extends Entity> type = random.nextBoolean() ? EntityType.BOAT : EntityType.SHULKER;
            Entity entity = c.spawn(type, c.origin.getX() + random.nextInt(16), random.nextInt(17) * 0.5, c.origin.getZ() + random.nextInt(16));
            entity.setNoGravity(true);
            if (entity instanceof MobEntity mob) {
                mob.setAiDisabled(true);
            }
        }
        PigEntity pig = c.spawn(EntityType.PIG, c.origin.getX() + 8, 12, c.origin.getZ() + 8);
        pig.setAiDisabled(true);
        pig.setNoGravity(true);

        c.at(5, () -> {
            WorldBorder border = c.world.getWorldBorder();
            if (nearBorder) {
                border.setCenter(c.origin.getX() + 8, c.origin.getZ() + 8);
                border.setSize(11);
            }
            if (addShape) {
                AddedCollision.set(pig, outside(c.origin.getX() + 2, c.origin.getZ() + 3.5, c.origin.getX() + 13.25, c.origin.getZ() + 13));
            }
            try {
                compareCollisions(c, random, pig);
            } finally {
                AddedCollision.set(null, null);
                if (nearBorder) {
                    border.setCenter(0, 0);
                    border.setSize(WorldBorder.STATIC_AREA_SIZE);
                }
                pig.discard();
            }
        });
    }

    private static void compareCollisions(TestContext c, Random random, PigEntity pig) {
        List<String> failures = new ArrayList<>();
        int count = 60000;
        for (int i = 0; i < count; i++) {
            double x = c.origin.getX() + coordinate(random, 16), y = coordinate(random, 9), z = c.origin.getZ() + coordinate(random, 16);
            pig.setPosition(x, y, z);
            pig.stepHeight = random.nextBoolean() ? 0.6F : 1.0F;
            pig.setOnGround(random.nextBoolean());
            boolean verticalOnly = random.nextInt(3) == 0;
            Vec3d movement = new Vec3d(verticalOnly ? 0 : movement(random), movement(random), verticalOnly ? 0 : movement(random));
            Box box = pig.getBoundingBox();
            List<VoxelShape> entities = vanillaEntityCollisions(c.world, pig, box.stretch(movement));

            String description = "entity at " + pig.getPos() + ", movement " + movement + ", step height " + pig.stepHeight + ", on ground " + pig.isOnGround();
            check(failures, "static movement", vanillaMovement(pig, movement, box, c.world, entities), Entity.adjustMovementForCollisions(pig, movement, box, c.world, entities), description);
            check(failures, "movement with stepping", vanillaMovementWithStepping(pig, movement), ((EntityInvoker) pig).invokeAdjustMovementForCollisions(movement), description);
            Box testBox = box.offset(movement).contract(random.nextInt(3) * 0.1);
            if (vanillaIsSpaceEmpty(c.world, pig, testBox) != c.world.isSpaceEmpty(pig, testBox)) {
                failures.add("isSpaceEmpty " + testBox + " " + description);
            }
        }
        assertTrue(failures.isEmpty(), failures.size() + " different results for " + count + " movements, e.g.\n" + String.join("\n", failures.subList(0, Math.min(5, failures.size()))));
    }

    private static List<VoxelShape> vanillaEntityCollisions(ServerWorld world, Entity entity, Box box) {
        List<VoxelShape> shapes = new ArrayList<>(world.getEntityCollisions(entity, box));
        if (entity == AddedCollision.entity) {
            shapes.add(AddedCollision.shape);
        }
        return shapes;
    }

    /**
     * Everything except for a room with infinite height, like the borders of Mine Cells.
     */
    private static VoxelShape outside(double minX, double minZ, double maxX, double maxZ) {
        VoxelShape room = VoxelShapes.cuboid(minX, Double.NEGATIVE_INFINITY, minZ, maxX, Double.POSITIVE_INFINITY, maxZ);
        return VoxelShapes.combineAndSimplify(VoxelShapes.UNBOUNDED, room, BooleanBiFunction.ONLY_FIRST);
    }

    private static void addedCollision(TestContext c) {
        for (BlockPos pos : BlockPos.iterate(c.pos(0, 0, 0), c.pos(15, 0, 15))) {
            c.set(pos, Blocks.STONE.getDefaultState());
        }
        c.at(5, () -> {
            Vec3d center = Vec3d.of(c.origin).add(8, 1, 8);
            for (EntityType<?> type : List.of(EntityType.PIG, EntityType.ITEM, EntityType.ARROW, EntityType.BOAT, EntityType.GHAST)) {
                for (double y : new double[]{0, 20}) {
                    Entity entity = type.create(c.world);
                    AddedCollision.set(entity, outside(center.x - 3, center.z - 3, center.x + 3, center.z + 3));
                    try {
                        checkRoom(entity, center.add(0, y, 0), 3, type + " at y offset " + y);
                    } finally {
                        AddedCollision.set(null, null);
                    }
                }
            }
        });
    }

    /**
     * Moves the entity to all sides of a square room without other obstacles.
     */
    private static void checkRoom(Entity entity, Vec3d center, double radius, String description) {
        double limit = radius - entity.getWidth() / 2;
        for (boolean onGround : new boolean[]{false, true}) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    entity.setPosition(center.add(x * (limit - 0.5), 0, z * (limit - 0.5)));
                    entity.setOnGround(onGround);
                    String message = description + ", on ground " + onGround + ", direction " + x + " " + z;
                    for (int i = 0; i < 3; i++) {
                        entity.move(MovementType.SELF, new Vec3d(x * 0.9, 0, z * 0.9));
                        assertClose(center.x + x * limit, entity.getX(), message);
                        assertClose(center.z + z * limit, entity.getZ(), message);
                        assertClose(center.y, entity.getY(), message);
                    }
                    //Movement in the room must not be affected
                    entity.move(MovementType.SELF, new Vec3d(x * -0.4, 0.25, z * -0.4));
                    assertClose(center.x + x * (limit - 0.4), entity.getX(), message + " back");
                    assertClose(center.z + z * (limit - 0.4), entity.getZ(), message + " back");
                    assertClose(center.y + 0.25, entity.getY(), message + " back");
                }
            }
        }
    }

    private static void assertClose(double expected, double actual, String message) {
        assertTrue(Math.abs(expected - actual) < 1e-5, message + ": expected " + expected + " but got " + actual);
    }

    /**
     * Uses the real dimension of the mod. The mod updates the border of an entity when the entity is ticked.
     */
    private static void mineCellsBorder(TestContext c) {
        c.at(1, () -> {
            ServerWorld prison = c.world.getServer().getWorld(RegistryKey.of(Registry.WORLD_KEY, new Identifier("minecells", "prison")));
            assertTrue(prison != null, "Missing dimension");
            PigEntity pig = EntityType.PIG.create(prison);
            pig.setAiDisabled(true);
            pig.setNoGravity(true);
            //The room is centered at (0.5, 0.5) with a size of 1023. The dimension is filled with blocks, so use the space above it
            Vec3d center = new Vec3d(0.5, prison.getTopY() + 10, 0.5);
            double limit = 511.5 - pig.getWidth() / 2;
            pig.setPosition(center.add(limit - 0.5, 0, 0));
            assertEquals(new Vec3d(0.9, 0, 0), ((EntityInvoker) pig).invokeAdjustMovementForCollisions(new Vec3d(0.9, 0, 0)), "Movement without room");
            pig.setPosition(center);
            pig.tick();
            checkRoom(pig, center, 511.5, "Pig");
        });
    }

    private static double coordinate(Random random, int limit) {
        if (random.nextInt(3) == 0) {
            return random.nextDouble() * limit;
        }
        //The pig is 0.9 blocks wide, so this aligns either the center or the hitbox with the blocks
        return random.nextInt(limit * 16) / 16D + (random.nextBoolean() ? 0.45F : 0) + OFFSETS[random.nextInt(OFFSETS.length)];
    }

    private static double movement(Random random) {
        return switch (random.nextInt(7)) {
            case 0 -> 0;
            case 1 -> -0.0784000015258789;
            case 2 -> random.nextInt(33) / 16D - 1;
            case 3 -> OFFSETS[random.nextInt(OFFSETS.length)];
            default -> (random.nextDouble() - 0.5) * 2;
        };
    }

    private static void check(List<String> failures, String name, Vec3d expected, Vec3d actual, String description) {
        if (expected.x != actual.x || expected.y != actual.y || expected.z != actual.z) {
            failures.add(name + ": expected " + precise(expected) + " but got " + precise(actual) + " for " + description);
        }
    }

    private static String precise(Vec3d vec) {
        return "(" + vec.x + ", " + vec.y + ", " + vec.z + ")";
    }

    private static List<VoxelShape> vanillaBlockCollisions(ServerWorld world, Entity entity, Box box) {
        List<VoxelShape> list = new ArrayList<>();
        new BlockCollisionSpliterator(world, entity, box).forEachRemaining(list::add);
        return list;
    }

    /**
     * [VanillaCopy] Entity#adjustMovementForCollisions(Entity, Vec3d, Box, World, List)
     */
    private static Vec3d vanillaMovement(Entity entity, Vec3d movement, Box box, ServerWorld world, List<VoxelShape> entityCollisions) {
        List<VoxelShape> collisions = new ArrayList<>(entityCollisions);
        WorldBorder worldBorder = world.getWorldBorder();
        if (worldBorder.canCollide(entity, box.stretch(movement))) {
            collisions.add(worldBorder.asVoxelShape());
        }
        collisions.addAll(vanillaBlockCollisions(world, entity, box.stretch(movement)));
        return EntityStaticInvoker.invokeAdjustMovementForCollisions(movement, box, collisions);
    }

    /**
     * [VanillaCopy] Entity#adjustMovementForCollisions(Vec3d)
     */
    private static Vec3d vanillaMovementWithStepping(Entity entity, Vec3d movement) {
        ServerWorld world = (ServerWorld) entity.world;
        Box box = entity.getBoundingBox();
        List<VoxelShape> list = vanillaEntityCollisions(world, entity, box.stretch(movement));
        Vec3d result = movement.lengthSquared() == 0.0 ? movement : vanillaMovement(entity, movement, box, world, list);
        boolean collidedX = movement.x != result.x;
        boolean collidedY = movement.y != result.y;
        boolean collidedZ = movement.z != result.z;
        boolean onGround = entity.isOnGround() || collidedY && movement.y < 0.0;
        if (entity.stepHeight > 0.0F && onGround && (collidedX || collidedZ)) {
            Vec3d step = vanillaMovement(entity, new Vec3d(movement.x, entity.stepHeight, movement.z), box, world, list);
            Vec3d up = vanillaMovement(entity, new Vec3d(0.0, entity.stepHeight, 0.0), box.stretch(movement.x, 0.0, movement.z), world, list);
            if (up.y < (double) entity.stepHeight) {
                Vec3d upThenHorizontal = vanillaMovement(entity, new Vec3d(movement.x, 0.0, movement.z), box.offset(up), world, list).add(up);
                if (upThenHorizontal.horizontalLengthSquared() > step.horizontalLengthSquared()) {
                    step = upThenHorizontal;
                }
            }
            if (step.horizontalLengthSquared() > result.horizontalLengthSquared()) {
                return step.add(vanillaMovement(entity, new Vec3d(0.0, -step.y + movement.y, 0.0), box.offset(step), world, list));
            }
        }
        return result;
    }

    /**
     * [VanillaCopy] CollisionView#isSpaceEmpty(Entity, Box)
     */
    private static boolean vanillaIsSpaceEmpty(ServerWorld world, Entity entity, Box box) {
        if (!vanillaBlockCollisions(world, entity, box).isEmpty() || !world.getEntityCollisions(entity, box).isEmpty()) {
            return false;
        }
        WorldBorder worldBorder = world.getWorldBorder();
        return !worldBorder.canCollide(entity, box) || !VoxelShapes.matchesAnywhere(worldBorder.asVoxelShape(), VoxelShapes.cuboid(box), BooleanBiFunction.AND);
    }

    private static void passengerOrder(TestContext c) {
        c.at(1, () -> {
            List<Entity> pigs = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                pigs.add(c.spawn(EntityType.PIG, c.origin.getX() + 8, 10, c.origin.getZ() + 8));
            }
            for (int i = 1; i < pigs.size(); i++) {
                assertTrue(pigs.get(i).startRiding(pigs.get(i - 1), true), "Could not start riding");
            }
            List<Entity> expected = new ArrayList<>();
            addPassengersAndSelf(expected, pigs.get(0));
            List<Entity> actual;
            try (Stream<Entity> stream = pigs.get(0).streamPassengersAndSelf()) {
                actual = stream.toList();
            }
            assertEquals(expected, actual, "Order of passengers and self");
            pigs.forEach(Entity::discard);
        });
    }

    private static void addPassengersAndSelf(List<Entity> list, Entity entity) {
        entity.getPassengerList().forEach(passenger -> addPassengersAndSelf(list, passenger));
        list.add(entity);
    }

    private static void dismountNavigation(TestContext c) {
        for (BlockPos pos : BlockPos.iterate(c.pos(0, -1, 0), c.pos(15, -1, 15))) {
            c.set(pos, Blocks.STONE.getDefaultState());
        }
        MobEntity vehicle = c.spawn(EntityType.HUSK, c.origin.getX() + 2.5, 0, c.origin.getZ() + 8.5);
        MobEntity passenger = c.spawn(EntityType.PIG, c.origin.getX() + 2.5, 0, c.origin.getZ() + 8.5);
        c.at(10, () -> {
            assertTrue(passenger.startRiding(vehicle, true), "Could not start riding");
            BlockPos start = vehicle.getBlockPos();
            BlockPos target = c.pos(start.getX() < c.origin.getX() + 8 ? 14 : 1, 0, 8);
            assertTrue(vehicle.getNavigation().startMovingTo(target.getX() + 0.5, 0, target.getZ() + 0.5, 1.0), "Could not find a path");
            passenger.stopRiding();
            Path path = vehicle.getNavigation().getCurrentPath();
            assertTrue(path != null, "No path");
            c.set(path.getNodePos(path.getLength() / 2), Blocks.STONE.getDefaultState());
            assertTrue(vehicle.getNavigation().getCurrentPath() != path, "Path was not recalculated");
            vehicle.discard();
            passenger.discard();
        });
    }

    private static void brainActivityChange(TestContext c) {
        c.at(1, () -> {
            VillagerEntity villager = c.spawn(EntityType.VILLAGER, c.origin.getX() + 8, 10, c.origin.getZ() + 8);
            Brain<LivingEntity> brain = Brain.createProfile(ImmutableList.of(), ImmutableList.<net.minecraft.entity.ai.brain.sensor.SensorType<? extends net.minecraft.entity.ai.brain.sensor.Sensor<? super LivingEntity>>>of()).deserialize(new Dynamic<>(NbtOps.INSTANCE, new NbtCompound()));
            List<String> started = new ArrayList<>();
            brain.setTaskList(Activity.CORE, 0, ImmutableList.of(
                    task(() -> {
                        started.add("core1");
                        brain.doExclusively(Activity.REST);
                    }),
                    task(() -> started.add("core2"))
            ));
            brain.setTaskList(Activity.IDLE, 1, ImmutableList.of(task(() -> started.add("idle"))));
            brain.setTaskList(Activity.REST, 2, ImmutableList.of(task(() -> started.add("rest"))));
            brain.setCoreActivities(Set.of(Activity.CORE));
            brain.doExclusively(Activity.IDLE);
            brain.tick(c.world, villager);
            assertEquals(List.of("core1", "core2", "rest"), started, "Started tasks");
            villager.discard();
        });
    }

    private static Task<LivingEntity> task(Runnable onRun) {
        return new Task<>(ImmutableMap.of()) {
            @Override
            protected void run(ServerWorld world, LivingEntity entity, long time) {
                onRun.run();
            }
        };
    }

    /**
     * Reloads the data packs with a changed fluid tag while a chunk section with the fluid is loaded.
     */
    private static void fluidTagReload(TestContext c) {
        for (BlockPos pos : BlockPos.iterate(c.pos(6, 0, 6), c.pos(10, 3, 10))) {
            c.set(pos, Blocks.GLASS.getDefaultState());
        }
        for (BlockPos pos : BlockPos.iterate(c.pos(7, 1, 7), c.pos(9, 3, 9))) {
            c.set(pos, Blocks.WATER.getDefaultState());
        }
        PigEntity pig = c.spawn(EntityType.PIG, c.origin.getX() + 8.5, 1.5, c.origin.getZ() + 8.5);
        //Do not swim out of the water
        pig.setAiDisabled(true);
        pig.setNoGravity(true);
        c.at(20, () -> {
            assertTrue(!pig.updateMovementInFluid(FluidTags.LAVA, 0.01), "In lava");
            assertTrue(pig.updateMovementInFluid(FluidTags.WATER, 0.01), "Not in water: " + pig + c.world.getBlockState(pig.getBlockPos()));
            java.nio.file.Path pack = c.world.getServer().getSavePath(WorldSavePath.DATAPACKS).resolve("water_is_lava");
            Files.createDirectories(pack.resolve("data/minecraft/tags/fluids"));
            Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":10,\"description\":\"\"}}");
            Files.writeString(pack.resolve("data/minecraft/tags/fluids/lava.json"), "{\"values\":[\"minecraft:water\"]}");
            c.command("reload");
        });
        c.at(400, () -> {
            assertTrue(Fluids.WATER.isIn(FluidTags.LAVA), "Tags were not reloaded");
            PigEntity newPig = c.spawn(EntityType.PIG, c.origin.getX() + 8.5, 1.5, c.origin.getZ() + 8.5);
            assertTrue(newPig.updateMovementInFluid(FluidTags.LAVA, 0.01), "Not in lava after reloading the tags");
        });
    }
}
