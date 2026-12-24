package me.jellysquid.mods.lithium.e2e;

import io.netty.buffer.Unpooled;
import me.jellysquid.mods.lithium.e2e.mixin.ChunkTicketManagerAccessor;
import me.jellysquid.mods.lithium.e2e.mixin.SerializingRegionBasedStorageInvoker;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.FluidState;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.world.ChunkTicket;
import net.minecraft.server.world.ChunkTicketManager;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.util.collection.SortedArraySet;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.registry.RegistryEntry;
import net.minecraft.world.TickPriority;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.explosion.ExplosionBehavior;
import net.minecraft.world.poi.PointOfInterest;
import net.minecraft.world.poi.PointOfInterestSet;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestStorage.OccupationStatus;
import net.minecraft.world.poi.PointOfInterestType;
import net.minecraft.world.tick.ChunkTickScheduler;
import net.minecraft.world.tick.OrderedTick;

import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static me.jellysquid.mods.lithium.e2e.TestContext.*;

/**
 * Scenarios for chunks, points of interest, explosions and scheduled ticks.
 */
public class WorldScenarios {
    public static void register(Map<String, Consumer<TestContext>> parallel, Map<String, Consumer<TestContext>> exclusive) {
        parallel.put("poi_search_results_and_order", WorldScenarios::poiSearch);
        parallel.put("explosion_affected_blocks", WorldScenarios::explosions);
        parallel.put("copied_block_palette_accepts_new_states", WorldScenarios::copyPalette);
        parallel.put("failed_palette_serialization_releases_lock", WorldScenarios::failedSerialization);
        parallel.put("removing_ticks_after_polling", WorldScenarios::tickScheduler);
        parallel.put("chunk_ticket_for_higher_status_in_same_tick", WorldScenarios::chunkTicketLevel);
        parallel.put("blocks_outside_of_height_limit_do_not_load_chunks", WorldScenarios::voidAir);
        if (Boolean.getBoolean("lithium.e2e.mixinAudit")) {
            exclusive.put("all_mixins_apply", WorldScenarios::mixinAudit);
        }
    }

    /**
     * Loads all classes that are targeted by mixins, to detect mixins that fail to apply. Disabled by default, because
     * the audit also includes the mixins of all other installed mods.
     */
    private static void mixinAudit(TestContext c) {
        c.at(1, () -> MixinEnvironment.getCurrentEnvironment().audit());
    }

    private static void poiSearch(TestContext c) {
        Random random = Random.create(123);
        PointOfInterestStorage storage = c.world.getPointOfInterestStorage();
        Block[] blocks = {Blocks.BELL, Blocks.COMPOSTER, Blocks.LECTERN, Blocks.BARREL};
        List<BlockPos> placed = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            BlockPos pos = c.pos(random.nextInt(48) - 16, random.nextInt(48) - 20, random.nextInt(48) - 16);
            if (c.world.getBlockState(pos).isAir()) {
                c.set(pos, blocks[i % blocks.length].getDefaultState());
                placed.add(pos);
            }
        }
        c.at(20, () -> {
            for (int i = 0; i < 400; i++) {
                BlockPos center = c.pos(random.nextInt(48) - 16, random.nextInt(64) - 28, random.nextInt(48) - 16);
                int radius = 1 + random.nextInt(30);
                BlockState state = blocks[random.nextInt(blocks.length)].getDefaultState();
                RegistryEntry<PointOfInterestType> searched = storage.getType(placed.stream().filter(pos -> c.world.getBlockState(pos).isOf(state.getBlock())).findFirst().orElseThrow()).orElseThrow();
                Predicate<RegistryEntry<PointOfInterestType>> type = entry -> entry == searched;
                Predicate<BlockPos> evenX = pos -> (pos.getX() & 1) == 0;

                List<BlockPos> expected = vanillaSearch(storage, c, placed, type, center, radius);
                String message = " around " + center + " with radius " + radius;
                assertEquals(expected, storage.getInCircle(type, center, radius, OccupationStatus.ANY).map(PointOfInterest::getPos).toList(), "Order" + message);
                assertEquals((long) expected.size(), storage.count(type, center, radius, OccupationStatus.ANY), "Count" + message);
                assertEquals(expected.stream().filter(evenX).findFirst(), storage.getPosition(type, evenX, center, radius, OccupationStatus.ANY), "First" + message);
                Comparator<BlockPos> distance = Comparator.comparingDouble(pos -> pos.getSquaredDistance(center));
                assertEquals(expected.stream().min(distance), storage.getNearestPosition(type, center, radius, OccupationStatus.ANY), "Nearest" + message);
                assertEquals(expected.stream().filter(evenX).min(distance), storage.getNearestPosition(type, evenX, center, radius, OccupationStatus.ANY), "Filtered nearest" + message);
                Optional<BlockPos> randomPosition = storage.getPosition(type, evenX, OccupationStatus.ANY, center, radius, random);
                assertEquals(expected.stream().anyMatch(evenX), randomPosition.isPresent(), "Random" + message);
                assertTrue(randomPosition.isEmpty() || expected.contains(randomPosition.get()), "Random" + message);
            }
        });
    }

    private static List<BlockPos> vanillaSearch(PointOfInterestStorage storage, TestContext c, List<BlockPos> placed, Predicate<RegistryEntry<PointOfInterestType>> type, BlockPos center, int radius) {
        List<BlockPos> list = new ArrayList<>();
        ChunkPos.stream(new ChunkPos(center), Math.floorDiv(radius, 16) + 1).forEach(chunkPos -> {
            for (int y = c.world.getBottomSectionCoord(); y < c.world.getTopSectionCoord(); y++) {
                //noinspection unchecked
                ((SerializingRegionBasedStorageInvoker<PointOfInterestSet>) storage).invokeGet(ChunkSectionPos.from(chunkPos, y).asLong()).ifPresent(set -> {
                    //Vanilla iterates a HashSet that was filled in the order of the block placement
                    Map<BlockPos, PointOfInterest> pois = new HashMap<>();
                    set.get(type, OccupationStatus.ANY).forEach(poi -> pois.put(poi.getPos(), poi));
                    Set<PointOfInterest> vanillaSet = new HashSet<>();
                    placed.stream().map(pois::get).filter(Objects::nonNull).forEach(vanillaSet::add);
                    assertEquals(pois.size(), vanillaSet.size(), "Points of interest in section");
                    vanillaSet.stream().map(PointOfInterest::getPos).filter(pos -> pos.getSquaredDistance(center) <= radius * radius).forEach(list::add);
                });
            }
        });
        return list;
    }

    private static void explosions(TestContext c) {
        Random random = Random.create(99);
        BlockState[] states = {Blocks.STONE.getDefaultState(), Blocks.DIRT.getDefaultState(), Blocks.OAK_PLANKS.getDefaultState(), Blocks.GLASS.getDefaultState(), Blocks.OBSIDIAN.getDefaultState()};
        for (BlockPos pos : BlockPos.iterate(c.pos(-4, 0, -4), c.pos(20, 24, 20))) {
            if (random.nextInt(3) != 0) {
                c.world.setBlockState(pos, states[random.nextInt(states.length)], 2 | 16);
            }
        }
        c.at(5, () -> {
            for (int i = 0; i < 1000; i++) {
                double[] center = {c.origin.getX() + 4 + random.nextDouble() * 8, c.origin.getY() + 6 + random.nextDouble() * 10, c.origin.getZ() + 4 + random.nextDouble() * 8};
                float power = 1 + random.nextInt(6);
                if (i % 2 == 0) {
                    moveRayToBlockCorner(random, center);
                    power = 1 + random.nextFloat();
                }
                boolean createFire = i % 4 < 2;
                Explosion explosion = new Explosion(c.world, null, null, null, center[0], center[1], center[2], power, createFire, Explosion.DestructionType.BREAK);
                c.world.random.setSeed(i);
                Set<BlockPos> expected = vanillaAffectedBlocks(c, explosion, center[0], center[1], center[2], power);
                c.world.random.setSeed(i);
                explosion.collectBlocksAndDamageEntities();
                Set<BlockPos> actual = new HashSet<>(explosion.getAffectedBlocks());
                if (!createFire) {
                    //Air blocks are irrelevant without fire
                    expected.removeIf(pos -> c.world.getBlockState(pos).isAir());
                    actual.removeIf(pos -> c.world.getBlockState(pos).isAir());
                }
                assertEquals(expected, actual, "Explosion " + i);
            }
        });
    }

    /**
     * Moves the center so that one of the steps of one explosion ray is directly next to a block corner. The block containing the
     * step depends on whether the step size is 0.3F like in vanilla or 0.3D.
     */
    private static void moveRayToBlockCorner(Random random, double[] center) {
        double[] direction = {random.nextBoolean() ? 1 : -1, random.nextInt(16) / 15.0F * 2.0F - 1.0F, random.nextInt(16) / 15.0F * 2.0F - 1.0F};
        double length = Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1] + direction[2] * direction[2]);
        int steps = 1 + random.nextInt(4);
        for (int axis = 0; axis < 3; axis++) {
            center[axis] = Math.floor(center[axis]) - steps * (direction[axis] / length) * ((0.3D + 0.3F) / 2);
        }
    }

    /**
     * [VanillaCopy] Explosion#collectBlocksAndDamageEntities
     */
    private static Set<BlockPos> vanillaAffectedBlocks(TestContext c, Explosion explosion, double centerX, double centerY, double centerZ, float power) {
        ExplosionBehavior behavior = new ExplosionBehavior();
        Set<BlockPos> set = new HashSet<>();
        for (int j = 0; j < 16; ++j) {
            for (int k = 0; k < 16; ++k) {
                for (int l = 0; l < 16; ++l) {
                    if (j == 0 || j == 15 || k == 0 || k == 15 || l == 0 || l == 15) {
                        double d = (float) j / 15.0F * 2.0F - 1.0F;
                        double e = (float) k / 15.0F * 2.0F - 1.0F;
                        double f = (float) l / 15.0F * 2.0F - 1.0F;
                        double g = Math.sqrt(d * d + e * e + f * f);
                        d /= g;
                        e /= g;
                        f /= g;
                        float h = power * (0.7F + c.world.random.nextFloat() * 0.6F);
                        double m = centerX;
                        double n = centerY;
                        double o = centerZ;
                        for (; h > 0.0F; h -= 0.22500001F) {
                            BlockPos blockPos = new BlockPos(m, n, o);
                            BlockState blockState = c.world.getBlockState(blockPos);
                            FluidState fluidState = c.world.getFluidState(blockPos);
                            Optional<Float> optional = behavior.getBlastResistance(explosion, c.world, blockPos, blockState, fluidState);
                            if (optional.isPresent()) {
                                h -= (optional.get() + 0.3F) * 0.3F;
                            }
                            if (h > 0.0F) {
                                set.add(blockPos);
                            }
                            m += d * 0.3F;
                            n += e * 0.3F;
                            o += f * 0.3F;
                        }
                    }
                }
            }
        }
        return set;
    }

    private static void copyPalette(TestContext c) {
        c.at(1, () -> {
            for (int numStates : new int[]{1, 2, 10, 30, 100, 300}) {
                PalettedContainer<BlockState> container = new PalettedContainer<>(Block.STATE_IDS, Blocks.AIR.getDefaultState(), PalettedContainer.PaletteProvider.BLOCK_STATE);
                for (int i = 0; i < 4096; i++) {
                    container.swapUnsafe(i & 15, i >> 8, i >> 4 & 15, Block.STATE_IDS.get(1 + i % numStates));
                }
                PalettedContainer<BlockState> copy = container.copy();
                BlockState newState = Blocks.BELL.getDefaultState();
                copy.swapUnsafe(3, 4, 5, newState);
                assertEquals(newState, copy.get(3, 4, 5), "New state in copy with " + numStates + " states");
                for (int i = 0; i < 4096; i++) {
                    BlockState expected = Block.STATE_IDS.get(1 + i % numStates);
                    assertEquals(expected, container.get(i & 15, i >> 8, i >> 4 & 15), "Original at " + i);
                    if (i != (4 << 8 | 5 << 4 | 3)) {
                        assertEquals(expected, copy.get(i & 15, i >> 8, i >> 4 & 15), "Copy at " + i);
                    }
                }
            }
        });
    }

    /**
     * Otherwise the next access of the chunk section blocks the server forever.
     */
    private static void failedSerialization(TestContext c) {
        c.at(1, () -> {
            PalettedContainer<BlockState> container = new PalettedContainer<>(Block.STATE_IDS, Blocks.AIR.getDefaultState(), PalettedContainer.PaletteProvider.BLOCK_STATE);
            int bits = 5;
            int states = 17;
            PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
            buf.writeByte(bits);
            buf.writeVarInt(states);
            for (int i = 0; i < states; i++) {
                buf.writeVarInt(i);
            }
            long[] storage = new long[MathHelper.ceilDiv(4096, 64 / bits)];
            Arrays.fill(storage, -1L);
            buf.writeLongArray(storage);
            container.readPacket(buf);

            boolean failed = false;
            try {
                container.serialize(Block.STATE_IDS, PalettedContainer.PaletteProvider.BLOCK_STATE);
            } catch (RuntimeException e) {
                failed = true;
            }
            assertTrue(failed, "Serialized a block that is not in the palette");

            Thread thread = new Thread(() -> {
                container.lock();
                container.unlock();
            }, "lithium-e2e lock test");
            thread.setDaemon(true);
            thread.start();
            thread.join(5000);
            assertTrue(!thread.isAlive(), "The container is still locked");
        });
    }

    private static void tickScheduler(TestContext c) {
        c.at(1, () -> {
            ChunkTickScheduler<Block> scheduler = new ChunkTickScheduler<>();
            assertEquals(null, scheduler.pollNextTick(), "Polled tick of empty scheduler");
            List<OrderedTick<Block>> expected = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                OrderedTick<Block> tick = new OrderedTick<>(Blocks.STONE, c.pos(i & 15, i >> 4, 0), 100, TickPriority.NORMAL, i % 2 == 0 ? i : -i);
                scheduler.scheduleTick(tick);
                expected.add(tick);
            }
            expected.sort(Comparator.comparingLong(OrderedTick::subTickOrder));
            for (int i = 0; i < 5; i++) {
                assertEquals(expected.remove(0), scheduler.pollNextTick(), "Polled tick");
            }
            Predicate<OrderedTick<Block>> predicate = tick -> tick.subTickOrder() % 3 == 0;
            scheduler.removeTicksIf(predicate);
            expected.removeIf(predicate);
            assertEquals(expected.size(), scheduler.getTickCount(), "Tick count");
            for (OrderedTick<Block> tick : expected) {
                assertEquals(tick, scheduler.peekNextTick(), "Peeked tick");
                assertEquals(tick, scheduler.pollNextTick(), "Polled tick");
            }
            assertEquals(null, scheduler.peekNextTick(), "Peeked tick");
        });
    }

    private static void chunkTicketLevel(TestContext c) {
        c.at(5, () -> {
            ServerChunkManager chunkManager = c.world.getChunkManager();
            ChunkPos pos = new ChunkPos(c.origin);
            chunkManager.getChunk(pos.x, pos.z, ChunkStatus.EMPTY, true);
            chunkManager.getChunk(pos.x, pos.z, ChunkStatus.FULL, true);
            ChunkTicketManager ticketManager = chunkManager.threadedAnvilChunkStorage.getTicketManager();
            SortedArraySet<ChunkTicket<?>> tickets = ((ChunkTicketManagerAccessor) ticketManager).getTicketsByPosition().get(pos.toLong());
            int level = tickets.stream().filter(ticket -> ticket.getType() == ChunkTicketType.UNKNOWN).mapToInt(ChunkTicket::getLevel).min().orElse(Integer.MAX_VALUE);
            assertEquals(33, level, "Ticket level");
        });
    }

    private static void voidAir(TestContext c) {
        c.at(1, () -> {
            BlockPos pos = new BlockPos(1_000_000 + MathHelper.floor(c.origin.getX()), 5000, 0);
            assertEquals(Blocks.VOID_AIR.getDefaultState(), c.world.getBlockState(pos), "Block");
            assertTrue(!c.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4), "Chunk is loaded");
        });
    }
}
