package me.jellysquid.mods.lithium.e2e;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.chunk.BlockEntityTickInvoker;

import org.apache.logging.log4j.LogManager;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static me.jellysquid.mods.lithium.e2e.TestContext.*;

/**
 * Scenarios for hoppers and sleeping block entities.
 */
public class BlockScenarios {
    public static void register(Map<String, Consumer<TestContext>> parallel, Map<String, Consumer<TestContext>> exclusive) {
        parallel.put("furnace_wakes_up_when_fuel_is_added_by_command", BlockScenarios::furnaceFuelCommand);
        parallel.put("brewing_stand_wakes_up_when_ingredient_is_added_by_command", BlockScenarios::brewingStandCommand);
        parallel.put("hopper_uses_double_chest_when_second_half_is_placed_later", BlockScenarios::chestHalfPlacedLater);
        parallel.put("hopper_extracts_from_double_chest_after_reconnecting", BlockScenarios::doubleChestReconnect);
        parallel.put("hopper_wakes_up_after_other_hopper_and_chest_half_changed", BlockScenarios::hopperReplacedAtChangedDoubleChest);
        parallel.put("two_hoppers_below_double_chest", BlockScenarios::twoHoppersBelowDoubleChest);
        parallel.put("sleeping_hopper_with_colliding_item_inserts_into_minecart", BlockScenarios::collidingItemMinecart);
        parallel.put("sleeping_hopper_with_colliding_item_inserts_into_hopper", BlockScenarios::collidingItemHopper);
        parallel.put("hopper_with_item_pushed_by_block_entity_inserts_into_sleeping_hopper", BlockScenarios::pushedItemHopper);
        parallel.put("double_chest_comparator_updates_first_half", c -> doubleChestComparatorUpdates(c, 0));
        parallel.put("double_chest_comparator_updates_second_half", c -> doubleChestComparatorUpdates(c, 27));
        parallel.put("hopper_chain_transfer_timing", BlockScenarios::hopperChainTiming);
        parallel.put("hopper_with_emptied_shadow_item_is_not_full", BlockScenarios::shadowItem);
        parallel.put("hopper_picks_up_items_in_section_order", BlockScenarios::itemPickupOrder);
        exclusive.put("block_entity_stops_ticking_outside_of_border_after_warning_change", BlockScenarios::worldBorderWarning);
    }

    //The time an item needs to pass 8 hoppers, measured without Lithium
    private static final int VANILLA_HOPPER_CHAIN_TIME = 50;

    private static void furnaceFuelCommand(TestContext c) {
        BlockPos pos = c.pos(8, 0, 8);
        c.set(pos, Blocks.FURNACE.getDefaultState());
        c.itemCommand(pos, 0, Items.RAW_IRON, "");
        c.at(40, () -> c.itemCommand(pos, 1, Items.COAL, ""));
        c.at(60, () -> {
            NbtCompound nbt = c.blockEntity(pos).createNbt();
            assertTrue(nbt.getShort("BurnTime") > 0, "Furnace does not burn: " + nbt);
        });
    }

    private static void brewingStandCommand(TestContext c) {
        BlockPos pos = c.pos(8, 0, 8);
        c.set(pos, Blocks.BREWING_STAND.getDefaultState());
        c.itemCommand(pos, 0, Items.POTION, "{Potion:\"minecraft:water\"}");
        c.itemCommand(pos, 4, Items.BLAZE_POWDER, "");
        c.at(40, () -> c.itemCommand(pos, 3, Items.NETHER_WART, ""));
        c.at(60, () -> {
            NbtCompound nbt = c.blockEntity(pos).createNbt();
            assertTrue(nbt.getShort("BrewTime") > 0, "Brewing stand does not brew: " + nbt);
        });
    }

    private static BlockState chestHalf(ChestType type) {
        return Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH).with(ChestBlock.CHEST_TYPE, type);
    }

    private static void chestHalfPlacedLater(TestContext c) {
        BlockPos hopper = c.pos(8, 0, 8);
        BlockPos left = hopper.up();
        BlockPos right = left.offset(ChestBlock.getFacing(chestHalf(ChestType.LEFT)));
        c.set(hopper.down(), Blocks.STONE.getDefaultState());
        c.set(hopper, Blocks.HOPPER.getDefaultState());
        //Like /setblock or structures, the block state of the first half is already final
        c.world.setBlockState(left, chestHalf(ChestType.LEFT), 2 | 16);
        c.at(30, () -> c.world.setBlockState(right, chestHalf(ChestType.RIGHT), 2 | 16));
        c.at(40, () -> c.inventory(right).setStack(5, new ItemStack(Items.DIAMOND, 1)));
        c.at(70, () -> assertEquals(1, count(c.inventory(hopper), Items.DIAMOND), "Diamonds in hopper"));
    }

    private static void doubleChestReconnect(TestContext c) {
        BlockPos hopper = c.pos(8, 0, 8);
        BlockPos left = hopper.up();
        BlockPos right = left.offset(ChestBlock.getFacing(chestHalf(ChestType.LEFT)));
        c.set(hopper.down(), Blocks.STONE.getDefaultState());
        c.world.setBlockState(left, chestHalf(ChestType.LEFT), 2 | 16);
        c.world.setBlockState(right, chestHalf(ChestType.RIGHT), 2 | 16);
        c.set(hopper, Blocks.HOPPER.getDefaultState());
        for (int round = 0; round < 4; round++) {
            int start = 30 + round * 60;
            int expected = round + 1;
            c.at(start, () -> c.inventory(right).setStack(3, new ItemStack(Items.DIAMOND, 1)));
            c.at(start + 20, () -> assertEquals(expected, count(c.inventory(hopper), Items.DIAMOND), "Diamonds in hopper"));
            c.at(start + 22, () -> c.set(right, Blocks.AIR.getDefaultState()));
            c.at(start + 40, () -> {
                c.world.setBlockState(left, chestHalf(ChestType.LEFT), 2 | 16);
                c.world.setBlockState(right, chestHalf(ChestType.RIGHT), 2 | 16);
            });
        }
    }

    /**
     * Listeners must work after all previous listeners were removed and a chest half invalidated its listeners.
     */
    private static void hopperReplacedAtChangedDoubleChest(TestContext c) {
        BlockPos hopper = c.pos(8, 0, 8);
        BlockPos left = hopper.up();
        BlockPos right = left.offset(ChestBlock.getFacing(chestHalf(ChestType.LEFT)));
        c.set(hopper.down(), Blocks.STONE.getDefaultState());
        c.world.setBlockState(left, chestHalf(ChestType.LEFT), 2 | 16);
        c.world.setBlockState(right, chestHalf(ChestType.RIGHT), 2 | 16);
        for (int round = 0; round < 2; round++) {
            BlockPos changed = round == 0 ? left : right;
            int start = 5 + round * 100;
            c.at(start, () -> c.set(hopper, Blocks.HOPPER.getDefaultState()));
            c.at(start + 20, () -> c.set(hopper, Blocks.AIR.getDefaultState()));
            c.at(start + 22, () -> c.world.setBlockState(changed, c.world.getBlockState(changed).with(ChestBlock.WATERLOGGED, true), 2 | 16));
            c.at(start + 24, () -> c.set(hopper, Blocks.HOPPER.getDefaultState()));
            c.at(start + 50, () -> c.inventory(changed).setStack(0, new ItemStack(Items.DIAMOND)));
            c.at(start + 70, () -> {
                assertEquals(1, count(c.inventory(hopper), Items.DIAMOND), "Diamonds in hopper");
                c.set(hopper, Blocks.AIR.getDefaultState());
            });
        }
    }

    private static void twoHoppersBelowDoubleChest(TestContext c) {
        BlockPos left = c.pos(8, 1, 8);
        BlockPos right = left.offset(ChestBlock.getFacing(chestHalf(ChestType.LEFT)));
        c.world.setBlockState(left, chestHalf(ChestType.LEFT), 2 | 16);
        c.world.setBlockState(right, chestHalf(ChestType.RIGHT), 2 | 16);
        for (BlockPos half : List.of(left, right)) {
            c.set(half.down(2), Blocks.STONE.getDefaultState());
            c.set(half.north().down(), Blocks.STONE.getDefaultState());
            c.set(half.north(), Blocks.COMPARATOR.getDefaultState());
            c.set(half.down(), Blocks.HOPPER.getDefaultState());
        }
        //One hopper can only pick up some of the items
        for (int i = 0; i < 5; i++) {
            c.inventory(right.down()).setStack(i, new ItemStack(i == 0 ? Items.DIAMOND : Items.STONE, 1));
        }
        c.at(20, () -> {
            doubleChest(c, left).setStack(0, new ItemStack(Items.DIRT, 3));
            doubleChest(c, left).setStack(30, new ItemStack(Items.DIAMOND, 7));
            doubleChest(c, left).setStack(53, new ItemStack(Items.APPLE, 64));
        });
        trace(c, 20, 160, "two hoppers", () -> count(c.inventory(left.down()), Items.DIRT) + "," + count(c.inventory(left.down()), Items.DIAMOND) + ","
                + count(c.inventory(right.down()), Items.DIAMOND) + "," + c.world.getBlockState(left).getComparatorOutput(c.world, left));
    }

    private static void collidingItemMinecart(TestContext c) {
        BlockPos hopper = c.pos(8, 0, 8);
        c.set(hopper.down(), Blocks.STONE.getDefaultState());
        c.set(hopper.east().down(), Blocks.STONE.getDefaultState());
        c.set(hopper, Blocks.HOPPER.getDefaultState().with(HopperBlock.FACING, Direction.EAST));
        fill(c.inventory(hopper));
        spawnItem(c, hopper.getX() + 0.5, hopper.getY() + 0.8, hopper.getZ() + 0.5, Items.DIRT).setNoGravity(false);
        ChestMinecartEntity[] minecart = new ChestMinecartEntity[1];
        c.at(41, () -> minecart[0] = c.spawn(EntityType.CHEST_MINECART, hopper.getX() + 1.5, hopper.getY(), hopper.getZ() + 0.5));
        trace(c, 42, 70, "minecart", () -> String.valueOf(count(minecart[0], Items.STONE)));
    }

    private static void collidingItemHopper(TestContext c) {
        for (int i = 0; i < 4; i++) {
            BlockPos hopper = c.pos(2 + i * 3, 0, 8);
            BlockPos receiver = hopper.south();
            c.set(hopper.down(), Blocks.STONE.getDefaultState());
            c.set(receiver.down(), Blocks.CHEST.getDefaultState());
            c.set(hopper, Blocks.HOPPER.getDefaultState().with(HopperBlock.FACING, Direction.SOUTH));
            c.set(receiver, Blocks.HOPPER.getDefaultState());
            fill(c.inventory(hopper));
            boolean locked = i % 2 == 1;
            boolean receiverSleeps = i < 2;
            BlockPos lock = hopper.north();
            BlockPos receiverChest = receiver.down();
            if (locked) {
                c.set(lock, Blocks.REDSTONE_BLOCK.getDefaultState());
            } else {
                fill(c.inventory(receiver));
                fill(c.inventory(receiverChest));
            }
            spawnItem(c, hopper.getX() + 0.5, hopper.getY() + 0.8, hopper.getZ() + 0.5, Items.DIRT).setNoGravity(false);
            for (int start = 40; start < 44; start++) {
                //Different start ticks, because items are only moved in some game ticks
                int offset = (start - 40) * 60;
                c.at(40 + offset + start - 40, () -> {
                    if (!receiverSleeps) {
                        c.inventory(receiver).setStack(0, new ItemStack(Items.DIAMOND));
                    }
                });
                c.at(45 + offset + start - 40, () -> {
                    if (locked) {
                        c.set(lock, Blocks.AIR.getDefaultState());
                    } else {
                        c.inventory(receiver).clear();
                    }
                });
                c.at(90 + offset, () -> {
                    if (locked) {
                        c.set(lock, Blocks.REDSTONE_BLOCK.getDefaultState());
                        c.inventory(receiver).clear();
                    } else {
                        fill(c.inventory(receiver));
                        fill(c.inventory(receiverChest));
                    }
                    fill(c.inventory(hopper));
                });
            }
            trace(c, 40, 280, "colliding item " + i, () -> count(c.inventory(hopper), Items.STONE) + "," + count(c.inventory(receiver), Items.STONE) + "," + c.blockEntity(receiver).createNbt().getInt("TransferCooldown"));
        }
    }

    /**
     * Pistons and shulker boxes move items while the block entities are ticked, which can be before the hoppers are ticked.
     */
    private static void pushedItemHopper(TestContext c) {
        for (int i = 0; i < 2; i++) {
            BlockPos hopper = c.pos(2 + i * 4, 0, 8);
            BlockPos receiver = hopper.south();
            ItemEntity item = new ItemEntity(c.world, hopper.getX() + 0.5, hopper.getY() + 0.8, hopper.getZ() + 0.5, new ItemStack(Items.DIRT), 0, 0, 0);
            c.world.addBlockEntityTicker(new BlockEntityTickInvoker() {
                private boolean removed;

                @Override
                public void tick() {
                    if (c.inventory(hopper).getStack(0).getCount() == 64) {
                        HopperBlockEntity.onEntityCollided(c.world, hopper, c.world.getBlockState(hopper), item, c.blockEntity(hopper));
                        this.removed = true;
                    }
                }

                @Override
                public boolean isRemoved() {
                    return this.removed;
                }

                @Override
                public BlockPos getPos() {
                    return hopper;
                }

                @Override
                public String getName() {
                    return "lithium-e2e:item_pusher";
                }
            });
            //Block entities are ticked in the order in which they are placed. The ticker needs the inventory of the hopper
            c.set(receiver.down(), Blocks.CHEST.getDefaultState());
            c.set(hopper.down(), Blocks.STONE.getDefaultState());
            for (BlockPos pos : i == 0 ? List.of(hopper, receiver) : List.of(receiver, hopper)) {
                c.set(pos, Blocks.HOPPER.getDefaultState().with(HopperBlock.FACING, pos == hopper ? Direction.SOUTH : Direction.DOWN));
            }
            c.at(41, () -> c.inventory(hopper).setStack(0, new ItemStack(Items.STONE, 64)));
            trace(c, 40, 80, "pushed item " + i, () -> count(c.inventory(hopper), Items.STONE) + "," + count(c.inventory(receiver), Items.STONE) + "," + count(c.inventory(receiver.down()), Items.STONE) + "," + c.blockEntity(receiver).createNbt().getInt("TransferCooldown"));
        }
    }

    private static void fill(Inventory inventory) {
        for (int i = 0; i < inventory.size(); i++) {
            inventory.setStack(i, new ItemStack(Items.STONE, 64));
        }
    }

    /**
     * Records a value in each game tick, and compares the recording to the recording of vanilla in {@code /vanilla_traces.properties}.
     */
    private static void trace(TestContext c, int start, int end, String name, Supplier<String> value) {
        List<String> trace = new ArrayList<>();
        for (int tick = start; tick <= end; tick++) {
            c.at(tick, () -> {
                String current = value.get();
                trace.add(!trace.isEmpty() && current.equals(lastValue(trace)) ? "" : current);
            });
        }
        c.at(end, () -> {
            String key = name.replace(' ', '_');
            String actual = String.join(";", trace);
            Properties properties = new Properties();
            try (InputStream stream = BlockScenarios.class.getResourceAsStream("/vanilla_traces.properties")) {
                properties.load(stream);
            }
            if (!actual.equals(properties.getProperty(key))) {
                LogManager.getLogger("lithium-e2e").error("TRACE {}={}", key, actual);
            }
            //Fail later, so all recordings of the scenario are logged
            c.at(end + 1, () -> assertEquals(properties.getProperty(key), actual, "Trace of " + name));
        });
    }

    private static String lastValue(List<String> trace) {
        for (int i = trace.size() - 1; i >= 0; i--) {
            if (!trace.get(i).isEmpty()) {
                return trace.get(i);
            }
        }
        return "";
    }

    /**
     * A failing extraction attempt takes out and puts back one item of each slot. The comparator updates of double chests
     * must be based on the content of the whole double chest.
     */
    private static void doubleChestComparatorUpdates(TestContext c, int slotOffset) {
        BlockPos hopper = c.pos(8, 0, 8);
        BlockPos left = hopper.up();
        BlockPos right = left.offset(ChestBlock.getFacing(chestHalf(ChestType.LEFT)));
        c.set(hopper.down(), Blocks.STONE.getDefaultState());
        c.world.setBlockState(left, chestHalf(ChestType.LEFT), 2 | 16);
        c.world.setBlockState(right, chestHalf(ChestType.RIGHT), 2 | 16);
        //Comparators near both halves, because comparator updates are only relevant with a nearby comparator
        for (BlockPos half : List.of(left, right)) {
            c.set(half.north().down(), Blocks.STONE.getDefaultState());
            c.set(half.north(), Blocks.COMPARATOR.getDefaultState());
        }
        c.set(hopper, Blocks.HOPPER.getDefaultState());
        Item[] blockers = {Items.STONE, Items.DIRT, Items.SAND, Items.GRAVEL, Items.GLASS};
        for (int i = 0; i < blockers.length; i++) {
            c.inventory(hopper).setStack(i, new ItemStack(blockers[i], 1));
        }

        //stack sizes close to the threshold of a single chest, a double chest and no threshold
        int[][] contents = {{64, 60}, {64, 64, 64, 55}, {64, 1}, {1}, {64, 64}, {60, 64}, {64, 64, 64, 56}};
        for (int content = 0; content < contents.length; content++) {
            int[] counts = contents[content];
            int start = 20 + content * 30;
            c.at(start, () -> {
                Inventory chest = doubleChest(c, left);
                chest.clear();
                for (int i = 0; i < counts.length; i++) {
                    chest.setStack(slotOffset + i, new ItemStack(Items.STICK, counts[i]));
                }
                chest.markDirty();
            });
            c.at(start + 20, () -> {
                ComparatorUpdateRecorder.start(left);
                ComparatorUpdateRecorder.start(right);
            });
            c.at(start + 21, () -> {
                List<Boolean> expected = expectedReductions(c, left, counts, slotOffset);
                BlockPos half = halfContainingSlot(c, left, right, slotOffset);
                List<Integer> updates = ComparatorUpdateRecorder.stop(half);
                List<Integer> otherUpdates = ComparatorUpdateRecorder.stop(half.equals(left) ? right : left);
                int strength = c.world.getBlockState(left).getComparatorOutput(c.world, left);
                List<Boolean> actual = new ArrayList<>();
                for (int update : updates) {
                    boolean reduced = update != strength;
                    //Consecutive updates with the same signal strength cannot be distinguished
                    if (actual.isEmpty() || actual.get(actual.size() - 1) != reduced) {
                        actual.add(reduced);
                    }
                }
                assertEquals(expected, normalize(actual), "Signal strength reductions for " + java.util.Arrays.toString(counts));
                assertEquals(List.of(), otherUpdates, "Updates of the other half");
                assertEquals(new ItemStack(Items.STICK, counts[0]).toString(), doubleChest(c, left).getStack(slotOffset).toString(), "Chest content");
            });
        }
    }

    private static Inventory doubleChest(TestContext c, BlockPos pos) {
        return ChestBlock.getInventory((ChestBlock) Blocks.CHEST, c.world.getBlockState(pos), c.world, pos, true);
    }

    private static BlockPos halfContainingSlot(TestContext c, BlockPos left, BlockPos right, int slot) {
        ItemStack stack = doubleChest(c, left).getStack(slot);
        return c.inventory(left).getStack(slot % 27) == stack ? left : right;
    }

    /**
     * @return the first two or three distinguishable updates
     */
    private static List<Boolean> normalize(List<Boolean> updates) {
        int first = updates.indexOf(true);
        return first == -1 ? updates.subList(0, Math.min(1, updates.size())) : updates.subList(0, first + 2);
    }

    private static List<Boolean> expectedReductions(TestContext c, BlockPos pos, int[] counts, int slotOffset) {
        net.minecraft.inventory.SimpleInventory copy = new net.minecraft.inventory.SimpleInventory(54);
        for (int i = 0; i < counts.length; i++) {
            copy.setStack(slotOffset + i, new ItemStack(Items.STICK, counts[i]));
        }
        int strength = net.minecraft.screen.ScreenHandler.calculateComparatorOutput((Inventory) copy);
        assertEquals(strength, c.world.getBlockState(pos).getComparatorOutput(c.world, pos), "Signal strength");
        List<Boolean> updates = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            copy.setStack(slotOffset + i, new ItemStack(Items.STICK, counts[i] - 1));
            boolean reduced = net.minecraft.screen.ScreenHandler.calculateComparatorOutput((Inventory) copy) != strength;
            copy.setStack(slotOffset + i, new ItemStack(Items.STICK, counts[i]));
            for (boolean update : new boolean[]{reduced, false}) {
                if (updates.isEmpty() || updates.get(updates.size() - 1) != update) {
                    updates.add(update);
                }
            }
        }
        return normalize(updates);
    }

    /**
     * Transfers one item through a chain of sleeping hoppers, with both orders of block entity ticking.
     */
    private static void hopperChainTiming(TestContext c) {
        int length = 8;
        for (int direction : new int[]{1, -1}) {
            int z = 8 + direction * 3;
            for (int i = 0; i < length; i++) {
                int x = direction == 1 ? i : length - 1 - i;
                c.set(c.pos(x, 0, z), Blocks.HOPPER.getDefaultState().with(HopperBlock.FACING, Direction.EAST));
            }
            BlockPos chest = c.pos(length, 0, z);
            c.set(chest, Blocks.CHEST.getDefaultState());
            c.at(50, () -> c.inventory(c.pos(0, 0, z)).setStack(0, new ItemStack(Items.DIAMOND)));
            int[] arrival = new int[1];
            for (int tick = 51; tick < 130; tick++) {
                int currentTick = tick;
                c.at(tick, () -> {
                    if (arrival[0] == 0 && count(c.inventory(chest), Items.DIAMOND) > 0) {
                        arrival[0] = currentTick - 50;
                    }
                });
            }
            c.at(130, () -> assertEquals(VANILLA_HOPPER_CHAIN_TIME, arrival[0], "Transfer time, direction " + direction));
        }
    }

    /**
     * Item shadowing: The same item stack object is in two inventories.
     */
    private static void shadowItem(TestContext c) {
        BlockPos hopper = c.pos(8, 0, 8);
        BlockPos otherHopper = c.pos(12, 0, 8);
        for (BlockPos pos : List.of(hopper, otherHopper)) {
            c.set(pos.down(), Blocks.STONE.getDefaultState());
            c.set(pos, Blocks.HOPPER.getDefaultState());
            c.set(pos.up(), Blocks.CHEST.getDefaultState());
        }
        ItemStack shared = new ItemStack(Items.STONE, 64);
        c.at(20, () -> {
            for (BlockPos pos : List.of(hopper, otherHopper)) {
                for (int i = 0; i < 5; i++) {
                    c.inventory(pos).setStack(i, i == 0 ? shared : new ItemStack(Items.STONE, 64));
                }
            }
        });
        c.at(40, () -> {
            c.inventory(hopper.up()).setStack(0, new ItemStack(Items.DIAMOND));
            c.inventory(otherHopper.up()).setStack(0, new ItemStack(Items.DIAMOND));
        });
        c.at(60, () -> {
            assertEquals(0, count(c.inventory(hopper), Items.DIAMOND), "Diamonds in full hopper");
            shared.setCount(0);
        });
        c.at(80, () -> {
            assertEquals(1, count(c.inventory(hopper), Items.DIAMOND), "Diamonds in first hopper");
            assertEquals(1, count(c.inventory(otherHopper), Items.DIAMOND), "Diamonds in second hopper");
        });
    }

    /**
     * The items are in two entity sections. Vanilla visits the section with the non-negative z coordinate first.
     */
    private static void itemPickupOrder(TestContext c) {
        Random random = Random.create(11);
        Item[] items = {Items.STONE, Items.DIAMOND, Items.APPLE, Items.STICK, Items.COAL, Items.PAPER};
        List<BlockPos> hoppers = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            BlockPos hopper = new BlockPos(c.origin.getX() + i * 2 - 8, 20, -1);
            c.set(hopper.down(), Blocks.STONE.getDefaultState());
            c.set(hopper, Blocks.HOPPER.getDefaultState());
            hoppers.add(hopper);
        }
        c.at(30, () -> {
            for (BlockPos hopper : hoppers) {
                for (Item item : items) {
                    spawnItem(c, hopper.getX() + random.nextDouble(), hopper.getY() + 1.2, hopper.getZ() + 0.4 + random.nextDouble() * 0.7, item);
                }
            }
        });
        List<Item> expected = new ArrayList<>();
        c.at(31, () -> hoppers.forEach(pos -> {
            //One item was already picked up
            assertEquals(1, items.length - (int) HopperBlockEntity.getInputItemEntities(c.world, c.blockEntity(pos)).stream().distinct().count(), "Picked up items");
            expected.add(HopperBlockEntity.getInputItemEntities(c.world, c.blockEntity(pos)).get(0).getStack().getItem());
        }));
        c.at(45, () -> {
            List<Item> actual = hoppers.stream().map(pos -> c.inventory(pos).getStack(1).getItem()).toList();
            assertEquals(expected, actual, "Second picked up items");
        });
    }

    private static ItemEntity spawnItem(TestContext c, double x, double y, double z, Item item) {
        ItemEntity entity = new ItemEntity(c.world, x, y, z, new ItemStack(item), 0, 0, 0);
        entity.setNoGravity(true);
        entity.setPickupDelayInfinite();
        assertTrue(c.world.spawnEntity(entity), "Could not spawn item");
        return entity;
    }

    private static void worldBorderWarning(TestContext c) {
        BlockPos pos = c.pos(8, 0, 8);
        c.set(pos, Blocks.FURNACE.getDefaultState());
        c.inventory(pos).setStack(0, new ItemStack(Items.RAW_IRON, 64));
        c.inventory(pos).setStack(1, new ItemStack(Items.COAL, 64));
        int[] burnTime = new int[1];
        c.at(20, () -> c.command("worldborder warning distance 7"));
        c.at(25, () -> c.command("worldborder center 100000 100000"));
        c.at(26, () -> c.command("worldborder set 100"));
        c.at(30, () -> burnTime[0] = c.blockEntity(pos).createNbt().getShort("BurnTime"));
        c.at(50, () -> {
            int newBurnTime = c.blockEntity(pos).createNbt().getShort("BurnTime");
            c.command("worldborder center 0 0");
            c.command("worldborder set 59999968");
            assertTrue(burnTime[0] > 0, "Furnace did not burn");
            assertEquals(burnTime[0], newBurnTime, "Burn time outside of the border");
        });
    }
}
