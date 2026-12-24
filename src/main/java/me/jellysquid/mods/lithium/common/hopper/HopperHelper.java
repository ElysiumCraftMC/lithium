package me.jellysquid.mods.lithium.common.hopper;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.InventoryProvider;
import net.minecraft.block.entity.*;
import net.minecraft.inventory.DoubleInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class HopperHelper {

    private static final VoxelShape CACHED_INPUT_VOLUME = Hopper.INPUT_AREA_SHAPE;
    private static final Box[] CACHED_INPUT_VOLUME_BOXES = CACHED_INPUT_VOLUME.getBoundingBoxes().toArray(new Box[0]);

    public static Box[] getHopperPickupVolumeBoxes(Hopper hopper) {
        VoxelShape inputAreaShape = hopper.getInputAreaShape();
        if (inputAreaShape == CACHED_INPUT_VOLUME) {
            return CACHED_INPUT_VOLUME_BOXES;
        }
        return inputAreaShape.getBoundingBoxes().toArray(new Box[0]);
    }

    /**
     * Gets the block inventory at the given position, exactly like vanilla gets it.
     * Needed because we don't want to search for entity inventories like the vanilla method does.
     *
     * @param world    world we are searching in
     * @param blockPos position of the block inventory
     * @return the block inventory at the given position
     */
    @Nullable
    public static Inventory vanillaGetBlockInventory(World world, BlockPos blockPos) {
        //[VanillaCopy]
        Inventory inventory = null;
        BlockState blockState = world.getBlockState(blockPos);
        Block block = blockState.getBlock();
        if (block instanceof InventoryProvider) {
            inventory = ((InventoryProvider)block).getInventory(blockState, world, blockPos);
        } else if (blockState.hasBlockEntity()) {
            BlockEntity blockEntity = world.getBlockEntity(blockPos);
            if (blockEntity instanceof Inventory) {
                inventory = (Inventory)blockEntity;
                if (inventory instanceof ChestBlockEntity && block instanceof ChestBlock) {
                    inventory = ChestBlock.getInventory((ChestBlock)block, blockState, world, blockPos, true);
                }
            }
        }
        return inventory;
    }

    public static boolean tryMoveSingleItem(Inventory to, ItemStack stack, @Nullable Direction fromDirection) {
        SidedInventory toSided = to instanceof SidedInventory ? ((SidedInventory) to) : null;
        if (toSided != null && fromDirection != null) {
            int[] slots = toSided.getAvailableSlots(fromDirection);

            for(int slotIndex = 0; slotIndex < slots.length; ++slotIndex) {
                if (tryMoveSingleItem(to, toSided, stack, slots[slotIndex], fromDirection)) {
                    return true; //caller needs to take the item from the original inventory and call to.markDirty()
                }
            }
        } else {
            int j = to.size();
            for(int slot = 0; slot < j; ++slot) {
                if (tryMoveSingleItem(to, toSided, stack, slot, fromDirection)) {
                    return true; //caller needs to take the item from the original inventory and call to.markDirty()
                }
            }
        }
        return false;
    }

    public static boolean tryMoveSingleItem(Inventory to, @Nullable SidedInventory toSided, ItemStack transferStack, int targetSlot, @Nullable Direction fromDirection) {
        ItemStack toStack = to.getStack(targetSlot);
        //Assumption: no mods depend on the the stack size of transferStack in isValid or canInsert, like vanilla doesn't
        if (to.isValid(targetSlot, transferStack) && (toSided == null || toSided.canInsert(targetSlot, transferStack, fromDirection))) {
            int toCount;
            if (toStack.isEmpty()) {
                ItemStack singleItem = transferStack.split(1);
                to.setStack(targetSlot, singleItem);
                return true; //caller needs to call to.markDirty()
            } else if (toStack.isOf(transferStack.getItem()) && toStack.getMaxCount() > (toCount = toStack.getCount()) && to.getMaxCountPerStack() > toCount && ItemStack.areNbtEqual(toStack, transferStack)) {
                transferStack.decrement(1);
                toStack.increment(1);
                return true; //caller needs to call to.markDirty()
            }
        }
        return false;
    }

    /**
     * Calculates the signal strength of the inventory like vanilla, but with one item less in the given slot.
     */
    private static int calculateReducedSignalStrength(LithiumStackList stackList, int maxCountPerStack, float contentWeight, int numOccupiedSlots, int reducedSlot) {
        int inventorySize = stackList.size();
        ItemStack reducedStack = stackList.get(reducedSlot);
        int occupiedSignalStrength = numOccupiedSlots - (reducedStack.getCount() == 1 ? 1 : 0) > 0 ? 1 : 0;

        float approximateStrength = (contentWeight - 1f / (float) Math.min(maxCountPerStack, reducedStack.getMaxCount())) / (float) inventorySize * 14.0F;
        if (Math.abs(approximateStrength - Math.round(approximateStrength)) > 1e-3F) {
            return MathHelper.floor(approximateStrength) + occupiedSignalStrength;
        }

        //The rounding errors matter when the strength is close to an integer. Therefore, sum up all slots in vanilla order.
        float exactWeight = 0f;
        for (int slot = 0; slot < inventorySize; ++slot) {
            ItemStack itemStack = stackList.get(slot);
            int count = itemStack.getCount() - (slot == reducedSlot ? 1 : 0);
            if (!itemStack.isEmpty() && count > 0) {
                exactWeight += (float) count / (float) Math.min(maxCountPerStack, itemStack.getMaxCount());
            }
        }
        exactWeight /= (float) inventorySize;
        return MathHelper.floor(exactWeight * 14.0F) + occupiedSignalStrength;
    }

    /**
     * @param from            the inventory whose failed extraction attempts send the comparator updates
     * @param fromStackList   the stack list of the inventory
     * @param parentInventory the double inventory which contains the inventory, or null
     * @param parentStackList the stack list of the double inventory, or null
     * @param slotOffset      the index of the first slot of the inventory in the double inventory
     */
    public static ComparatorUpdatePattern determineComparatorUpdatePattern(Inventory from, LithiumStackList fromStackList, @Nullable DoubleInventory parentInventory, @Nullable LithiumDoubleStackList parentStackList, int slotOffset) {
        if ((from instanceof HopperBlockEntity) || !(from instanceof LootableContainerBlockEntity)) {
            return ComparatorUpdatePattern.NO_UPDATE;
        }

        //Comparators measure the whole double inventory
        LithiumStackList measuredStackList = parentStackList != null ? parentStackList : fromStackList;
        int maxCountPerStack = parentInventory != null ? parentInventory.getMaxCountPerStack() : from.getMaxCountPerStack();

        //calculate the signal strength of the inventory, but also keep the content weight variable
        float contentWeight = 0f;
        int numOccupiedSlots = 0;

        for (int j = 0; j < measuredStackList.size(); ++j) {
            ItemStack itemStack = measuredStackList.get(j);
            if (!itemStack.isEmpty()) {
                contentWeight += itemStack.getCount() / (float) Math.min(maxCountPerStack, itemStack.getMaxCount());
                ++numOccupiedSlots;
            }
        }
        float f = contentWeight;
        f /= (float) measuredStackList.size();
        int originalSignalStrength = MathHelper.floor(f * 14.0F) + (numOccupiedSlots > 0 ? 1 : 0);


        ComparatorUpdatePattern updatePattern = ComparatorUpdatePattern.NO_UPDATE;
        //check the signal strength change when failing to extract from each slot
        int[] availableSlots = from instanceof SidedInventory ? ((SidedInventory) from).getAvailableSlots(Direction.DOWN) : null;
        SidedInventory sidedInventory = from instanceof SidedInventory ? (SidedInventory) from : null;
        int fromSize = availableSlots != null ? availableSlots.length : from.size();
        for (int i = 0; i < fromSize; i++) {
            int fromSlot = availableSlots != null ? availableSlots[i] : i;
            ItemStack itemStack = fromStackList.get(fromSlot);
            if (!itemStack.isEmpty() && (sidedInventory == null || sidedInventory.canExtract(fromSlot, itemStack, Direction.DOWN))) {
                int newSignalStrength = calculateReducedSignalStrength(measuredStackList, maxCountPerStack, contentWeight, numOccupiedSlots, slotOffset + fromSlot);
                if (newSignalStrength != originalSignalStrength) {
                    updatePattern = updatePattern.thenDecrementUpdateIncrementUpdate();
                } else {
                    updatePattern = updatePattern.thenUpdate();
                }
                if (!updatePattern.isChainable()) {
                    break; //if the pattern is indistinguishable from all extensions of the pattern, stop iterating
                }
            }
        }
        return updatePattern;
    }

    public static Inventory replaceDoubleInventory(Inventory blockInventory) {
        if (blockInventory instanceof DoubleInventory doubleInventory) {
            doubleInventory = LithiumDoubleInventory.getLithiumInventory(doubleInventory);
            if (doubleInventory != null) {
                return doubleInventory;
            }
        }
        return blockInventory;
    }
}
