package me.jellysquid.mods.lithium.common.hopper;

import me.jellysquid.mods.lithium.api.inventory.LithiumDefaultedList;
import me.jellysquid.mods.lithium.common.block.entity.inventory_change_tracking.InventoryChangeTracker;
import me.jellysquid.mods.lithium.mixin.block.hopper.DefaultedListAccessor;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.DoubleInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class LithiumStackList extends DefaultedList<ItemStack> implements LithiumDefaultedList {
    final int maxCountPerStack;

    protected int cachedSignalStrength;
    private ComparatorUpdatePattern cachedComparatorUpdatePattern;
    //The parent stack list and its mod count the cached pattern was created for. Null for inventories that aren't double inventories.
    private LithiumDoubleStackList cachedComparatorUpdatePatternParent;
    private long cachedComparatorUpdatePatternParentModCount;
    private boolean signalStrengthOverride;

    private long modCount;
    private int occupiedSlots;
    private int fullSlots;
    //Stacks with more items than the maximum count. Vanilla does not always handle them as full stacks.
    private int overstackedSlots;
    LithiumDoubleStackList parent; //only used for double chests

    InventoryChangeTracker inventoryModificationCallback;

    public LithiumStackList(DefaultedList<ItemStack> original, int maxCountPerStack) {
        //noinspection unchecked
        super(((DefaultedListAccessor<ItemStack>) original).getDelegate(), ItemStack.EMPTY);
        this.maxCountPerStack = maxCountPerStack;

        this.cachedSignalStrength = -1;
        this.cachedComparatorUpdatePattern = null;
        this.modCount = 0;
        this.signalStrengthOverride = false;

        this.occupiedSlots = 0;
        this.fullSlots = 0;
        this.overstackedSlots = 0;
        int size = this.size();
        for (int i = 0; i < size; i++) {
            ItemStack stack = this.get(i);
            if (!stack.isEmpty()) {
                this.occupiedSlots++;
                this.fullSlots += isFullCount(stack, stack.getCount());
                this.overstackedSlots += isOverstackedCount(stack, stack.getCount());
                //noinspection ConstantConditions
                ((StorableItemStack) (Object) stack).registerToInventory(this, i);
            }
        }

        this.inventoryModificationCallback = null;
    }

    public LithiumStackList(int maxCountPerStack) {
        super(null, ItemStack.EMPTY);
        this.maxCountPerStack = maxCountPerStack;
        this.cachedSignalStrength = -1;
        this.inventoryModificationCallback = null;
    }
    public long getModCount() {
        return this.modCount;
    }

    public void changedALot() {
        this.changed();

        //fix the slot mapping of all stacks in the inventory
        //fix occupied/full slot counters
        this.occupiedSlots = 0;
        this.fullSlots = 0;
        this.overstackedSlots = 0;
        int size = this.size();
        //noinspection ForLoopReplaceableByForEach
        for (int i = 0; i < size; i++) {
            ItemStack stack = this.get(i);
            if (!stack.isEmpty()) {
                this.occupiedSlots++;
                this.fullSlots += isFullCount(stack, stack.getCount());
                this.overstackedSlots += isOverstackedCount(stack, stack.getCount());
                //noinspection ConstantConditions
                ((StorableItemStack) (Object) stack).unregisterFromInventory(this);
            }
        }
        for (int i = 0; i < size; i++) {
            ItemStack stack = this.get(i);
            if (!stack.isEmpty()) {
                //noinspection ConstantConditions
                ((StorableItemStack) (Object) stack).registerToInventory(this, i);
            }
        }

    }

    public void beforeSlotCountChange(int slot, int newCount) {
        ItemStack stack = this.get(slot);
        int count = stack.getCount();
        if (newCount <= 0) {
            //noinspection ConstantConditions
            ((StorableItemStack) (Object) stack).unregisterFromInventory(this, slot);
        }
        this.occupiedSlots -= newCount <= 0 ? 1 : 0;
        this.fullSlots += isFullCount(stack, newCount) - isFullCount(stack, count);
        this.overstackedSlots += isOverstackedCount(stack, newCount) - isOverstackedCount(stack, count);
        this.changed();
    }

    /**
     * Method that must be invoked before or after a change of the inventory to update important values. If done too
     * early or too late, behavior might be incorrect.
     */
    public void changed() {
        this.cachedSignalStrength = -1;
        this.cachedComparatorUpdatePattern = null;
        this.modCount++;

        InventoryChangeTracker inventoryModificationCallback = this.inventoryModificationCallback;
        if (inventoryModificationCallback != null) {
            this.inventoryModificationCallback = null;
            inventoryModificationCallback.emitContentModified();
        }
    }

    @Override
    public ItemStack set(int index, ItemStack element) {
        ItemStack replaced = super.set(index, element);
        ItemStack previous = replaced;
        //Handle stack resurrection: The stack count was set to 0, which unregistered the stack. Then the count was
        //increased again, and the same stack is set into the slot. The slot was tracked as empty slot since then.
        //noinspection ConstantConditions
        if (previous == element && !element.isEmpty() && !((StorableItemStack) (Object) element).isRegisteredToInventory(this, index)) {
            previous = ItemStack.EMPTY;
        }

        if (previous != element) {
            if (!previous.isEmpty()) {
                //noinspection ConstantConditions
                ((StorableItemStack) (Object) previous).unregisterFromInventory(this, index);
            }
            if (!element.isEmpty()) {
                //noinspection ConstantConditions
                ((StorableItemStack) (Object) element).registerToInventory(this, index);
            }

            this.occupiedSlots += (previous.isEmpty() ? 1 : 0) - (element.isEmpty() ? 1 : 0);
            this.fullSlots += isFullCount(element, element.getCount()) - isFullCount(previous, previous.getCount());
            this.overstackedSlots += isOverstackedCount(element, element.getCount()) - isOverstackedCount(previous, previous.getCount());
            this.changed();
        }

        return replaced;
    }

    @Override
    public void add(int slot, ItemStack element) {
        super.add(slot, element);
        if (!element.isEmpty()) {
            //noinspection ConstantConditions
            ((StorableItemStack) (Object) element).registerToInventory(this, this.indexOf(element));
        }
        this.changedALot();
    }

    @Override
    public ItemStack remove(int index) {
        ItemStack previous = super.remove(index);
        //noinspection ConstantConditions
        ((StorableItemStack) (Object) previous).unregisterFromInventory(this, index);
        this.changedALot();
        return previous;
    }

    @Override
    public void clear() {
        int size = this.size();
        for (int i = 0; i < size; i++) {
            ItemStack stack = this.get(i);
            if (!stack.isEmpty()) {
                //noinspection ConstantConditions
                ((StorableItemStack) (Object) stack).unregisterFromInventory(this, i);
            }
        }
        super.clear();
        this.changedALot();
    }

    public boolean hasSignalStrengthOverride() {
        return this.signalStrengthOverride;
    }

    public int getSignalStrength(Inventory inventory) {
        if (this.signalStrengthOverride) {
            return 0;
        }
        int signalStrength = this.cachedSignalStrength;
        if (signalStrength == -1) {
            return this.cachedSignalStrength = this.calculateSignalStrength(inventory.size());
        }
        return signalStrength;
    }

    /**
     * [VanillaCopy] {@link net.minecraft.screen.ScreenHandler#calculateComparatorOutput(Inventory)}
     *
     * @return the signal strength for this inventory
     */
    int calculateSignalStrength(int inventorySize) {
        int i = 0;
        float f = 0.0F;

        inventorySize = Math.min(inventorySize, this.size());
        for (int j = 0; j < inventorySize; ++j) {
            ItemStack itemStack = this.get(j);
            if (!itemStack.isEmpty()) {
                f += (float) itemStack.getCount() / (float) Math.min(this.maxCountPerStack, itemStack.getMaxCount());
                ++i;
            }
        }

        f /= (float) inventorySize;
        return MathHelper.floor(f * 14.0F) + (i > 0 ? 1 : 0);
    }

    public void setReducedSignalStrengthOverride() {
        this.signalStrengthOverride = true;
    }

    public void clearSignalStrengthOverride() {
        this.signalStrengthOverride = false;
    }


    /**
     * @param thisInventory   the blockentity / inventory that this stacklist is inside
     * @param parentStackList the stacklist of the double inventory that comparators read from, null if thisInventory is not part of a double inventory
     * @param parentInventory the double inventory that comparators read from, null if thisInventory is not part of a double inventory
     * @param slotOffset      the index of the first slot of thisInventory in the parentInventory
     */
    public void runComparatorUpdatePatternOnFailedExtract(Inventory thisInventory, @Nullable LithiumDoubleStackList parentStackList, @Nullable DoubleInventory parentInventory, int slotOffset) {
        if (thisInventory instanceof BlockEntity) {
            long parentModCount = parentStackList != null ? parentStackList.getModCount() : 0;
            if (this.cachedComparatorUpdatePattern == null || this.cachedComparatorUpdatePatternParent != parentStackList || this.cachedComparatorUpdatePatternParentModCount != parentModCount) {
                this.cachedComparatorUpdatePattern = HopperHelper.determineComparatorUpdatePattern(thisInventory, this, parentInventory, parentStackList, slotOffset);
                this.cachedComparatorUpdatePatternParent = parentStackList;
                this.cachedComparatorUpdatePatternParentModCount = parentModCount;
            }
            LithiumStackList topLevelStackList = parentStackList != null ? parentStackList : this;
            this.cachedComparatorUpdatePattern.apply((BlockEntity) thisInventory, topLevelStackList);
        }
    }

    public boolean maybeSendsComparatorUpdatesOnFailedExtract() {
        return this.cachedComparatorUpdatePattern == null || this.cachedComparatorUpdatePattern != ComparatorUpdatePattern.NO_UPDATE;
    }

    public int getOccupiedSlots() {
        return this.occupiedSlots;
    }

    /**
     * @return whether no slot can receive more items, like {@code HopperBlockEntity.isInventoryFull}
     */
    public boolean isFull() {
        return this.fullSlots == this.size();
    }

    /**
     * @return whether all slots contain exactly the maximum count of items, like {@code HopperBlockEntity.isFull}
     */
    public boolean isFullExact() {
        return this.isFull() && this.overstackedSlots == 0;
    }

    private static int isFullCount(ItemStack stack, int count) {
        return count >= stack.getMaxCount() ? 1 : 0;
    }

    private static int isOverstackedCount(ItemStack stack, int count) {
        return count > stack.getMaxCount() ? 1 : 0;
    }

    /**
     * Failed extraction attempts, e.g. from a second hopper under a double chest, remove and restore an item. Even though
     * the inventory is the same as before, the mod count increases, causing other hoppers to assume the inventory changed.
     *
     * @param amount amount to subtract from the mod count
     * @param slot   index of the affected slot
     */
    public void rollbackModCount(int amount, int slot) {
        this.modCount -= amount;
    }
    @Override
    public void changedInteractionConditions() {
        this.changed();
    }


    /**
     * Links the stack list to the corresponding block entity to propagate the next inventory change
     */
    public void setInventoryModificationCallback(@NotNull InventoryChangeTracker inventoryModificationCallback) {
        if (this.inventoryModificationCallback != null && this.inventoryModificationCallback != inventoryModificationCallback) {
            this.inventoryModificationCallback.emitCallbackReplaced();
        }
        this.inventoryModificationCallback = inventoryModificationCallback;
    }

    public void removeInventoryModificationCallback(@NotNull InventoryChangeTracker inventoryModificationCallback) {
        if (this.inventoryModificationCallback != null && this.inventoryModificationCallback == inventoryModificationCallback) {
            this.inventoryModificationCallback = null;
        }
    }
}
