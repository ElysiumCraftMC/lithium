package me.jellysquid.mods.lithium.e2e;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;

import java.util.Objects;
import java.util.TreeMap;

/**
 * One running scenario. The scenario schedules its actions and assertions at game ticks relative to its start.
 */
public class TestContext {
    public final ServerWorld world;
    public final BlockPos origin;
    final TreeMap<Integer, Action> actions = new TreeMap<>();
    int age = 0;

    public interface Action {
        void run() throws Throwable;
    }

    public TestContext(ServerWorld world, BlockPos origin) {
        this.world = world;
        this.origin = origin;
    }

    public void at(int tick, Action action) {
        Action previous = this.actions.get(tick);
        this.actions.put(tick, previous == null ? action : () -> {
            previous.run();
            action.run();
        });
    }

    public BlockPos pos(int x, int y, int z) {
        return this.origin.add(x, y, z);
    }

    public void set(BlockPos pos, BlockState state) {
        this.world.setBlockState(pos, state);
    }

    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> T blockEntity(BlockPos pos) {
        return (T) Objects.requireNonNull(this.world.getBlockEntity(pos), () -> "No block entity at " + pos);
    }

    public Inventory inventory(BlockPos pos) {
        return (Inventory) this.<BlockEntity>blockEntity(pos);
    }

    public <T extends Entity> T spawn(EntityType<T> type, double x, double y, double z) {
        T entity = Objects.requireNonNull(type.create(this.world));
        entity.refreshPositionAndAngles(x, y, z, 0, 0);
        assertTrue(this.world.spawnEntity(entity), "Could not spawn " + type);
        return entity;
    }

    /**
     * Uses the command instead of directly modifying the inventory to test the actual user facing behavior.
     */
    public void itemCommand(BlockPos pos, int slot, Item item, String nbt) {
        this.command("item replace block %d %d %d container.%d with %s%s".formatted(pos.getX(), pos.getY(), pos.getZ(), slot, Registry.ITEM.getId(item), nbt));
    }

    public void command(String command) {
        this.world.getServer().getCommandManager().executeWithPrefix(this.world.getServer().getCommandSource().withWorld(this.world), command);
    }

    public static int count(Inventory inventory, Item item) {
        int count = 0;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            count += stack.isOf(item) ? stack.getCount() : 0;
        }
        return count;
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected " + expected + " but got " + actual);
        }
    }
}
