package me.jellysquid.mods.lithium.common.hopper;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import me.jellysquid.mods.lithium.api.inventory.LithiumInventory;
import me.jellysquid.mods.lithium.common.block.entity.inventory_change_tracking.InventoryChangeEmitter;
import me.jellysquid.mods.lithium.common.block.entity.inventory_change_tracking.InventoryChangeListener;
import me.jellysquid.mods.lithium.common.block.entity.inventory_change_tracking.InventoryChangeTracker;
import me.jellysquid.mods.lithium.common.block.entity.inventory_comparator_tracking.ComparatorTracker;
import me.jellysquid.mods.lithium.mixin.block.hopper.DoubleInventoryAccessor;
import net.minecraft.inventory.DoubleInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.Direction;

public class LithiumDoubleInventory extends DoubleInventory implements LithiumInventory, InventoryChangeTracker, InventoryChangeEmitter, InventoryChangeListener, ComparatorTracker {

    private final LithiumInventory first;
    private final LithiumInventory second;

    private LithiumStackList doubleStackList;

    ReferenceOpenHashSet<InventoryChangeListener> inventoryChangeListeners = null;
    ReferenceOpenHashSet<InventoryChangeListener> inventoryHandlingTypeListeners = null;

    /**
     * This method returns the same LithiumDoubleInventory instance for equal (same children in same order)
     * doubleInventory parameters until {@link #emitRemoved()} is called. After that a new LithiumDoubleInventory object
     * may be in use.
     *
     * @param doubleInventory A double inventory
     * @return The only non-removed LithiumDoubleInventory instance for the double inventory. Null if not compatible
     */
    public static LithiumDoubleInventory getLithiumInventory(DoubleInventory doubleInventory) {
        if (doubleInventory instanceof LithiumDoubleInventory lithiumDoubleInventory) {
            return lithiumDoubleInventory;
        }

        if (doubleInventory.getClass() != DoubleInventory.class) {
            return null; //Avoid replacing modded double inventories
        }

        Inventory vanillaFirst = ((DoubleInventoryAccessor) doubleInventory).getFirst();
        Inventory vanillaSecond = ((DoubleInventoryAccessor) doubleInventory).getSecond();
        if (vanillaFirst != vanillaSecond && isCompatible(vanillaFirst) && isCompatible(vanillaSecond)) {
            LithiumInventory first = (LithiumInventory) vanillaFirst;
            LithiumInventory second = (LithiumInventory) vanillaSecond;
            return LithiumDoubleStackList.getOrCreate(
                    first, second,
                    InventoryHelper.getLithiumStackList(first),
                    InventoryHelper.getLithiumStackList(second)
            ).doubleInventory;
        }
        return null;
    }

    private static boolean isCompatible(Inventory inventory) {
        return inventory instanceof LithiumInventory && inventory instanceof InventoryChangeTracker && inventory instanceof ComparatorTracker;
    }

    LithiumDoubleInventory(LithiumInventory first, LithiumInventory second) {
        super(first, second);
        this.first = first;
        this.second = second;
    }

    void setDoubleStackList(LithiumStackList doubleStackList) {
        if (this.doubleStackList != null) {
            throw new IllegalStateException("DoubleStackList already set!");
        }
        this.doubleStackList = doubleStackList;
    }

    @Override
    public void emitContentModified() {
        ReferenceOpenHashSet<InventoryChangeListener> inventoryChangeListeners = this.inventoryChangeListeners;
        if (inventoryChangeListeners != null) {
            for (InventoryChangeListener inventoryChangeListener : inventoryChangeListeners) {
                inventoryChangeListener.handleInventoryContentModified(this);
            }
            inventoryChangeListeners.clear();
        }
    }

    @Override
    public void emitStackListReplaced() {
        this.invalidateChangeListening();
    }

    @Override
    public void emitRemoved() {
        this.invalidateChangeListening();
    }

    private void invalidateChangeListening() {
        //Invalidate listeners to this inventory
        ReferenceOpenHashSet<InventoryChangeListener> listeners = this.inventoryHandlingTypeListeners;
        this.inventoryHandlingTypeListeners = null; //Prevent concurrent modification
        if (listeners != null && !listeners.isEmpty()) {
            listeners.forEach(listener -> listener.handleInventoryRemoved(this));
        }

        if (this.inventoryChangeListeners != null) {
            this.inventoryChangeListeners.clear();
        }

        //Invalidate own listening
        if (this.inventoryHandlingTypeListeners == null) {
            ((InventoryChangeTracker) this.first).stopListenForMajorInventoryChanges(this);
            ((InventoryChangeTracker) this.second).stopListenForMajorInventoryChanges(this);
        }
    }

    @Override
    public void emitFirstComparatorAdded() {
        ReferenceOpenHashSet<InventoryChangeListener> inventoryChangeListeners = this.inventoryChangeListeners;
        if (inventoryChangeListeners != null && !inventoryChangeListeners.isEmpty()) {
            inventoryChangeListeners.removeIf(inventoryChangeListener -> inventoryChangeListener.handleComparatorAdded(this));
        }
    }

    @Override
    public void forwardContentChangeOnce(InventoryChangeListener inventoryChangeListener, LithiumStackList stackList) {
        if (this.inventoryChangeListeners == null) {
            this.inventoryChangeListeners = new ReferenceOpenHashSet<>(1);
        }
        //Always listen to both halves. They might have dropped this listener while no major inventory changes were forwarded
        ((InventoryChangeTracker) this.first).listenForContentChangesOnce(InventoryHelper.getLithiumStackList(this.first), this);
        ((InventoryChangeTracker) this.second).listenForContentChangesOnce(InventoryHelper.getLithiumStackList(this.second), this);
        this.inventoryChangeListeners.add(inventoryChangeListener);
    }

    @Override
    public void forwardMajorInventoryChanges(InventoryChangeListener inventoryChangeListener) {
        if (this.inventoryHandlingTypeListeners == null) {
            this.inventoryHandlingTypeListeners = new ReferenceOpenHashSet<>(1);
        }
        if (this.inventoryHandlingTypeListeners.isEmpty()) {
            ((InventoryChangeTracker) this.first).listenForMajorInventoryChanges(this);
            ((InventoryChangeTracker) this.second).listenForMajorInventoryChanges(this);
        }
        this.inventoryHandlingTypeListeners.add(inventoryChangeListener);
    }

    @Override
    public void stopForwardingMajorInventoryChanges(InventoryChangeListener inventoryChangeListener) {
        if (this.inventoryHandlingTypeListeners != null) {
            this.inventoryHandlingTypeListeners.remove(inventoryChangeListener);
            if (this.inventoryHandlingTypeListeners.isEmpty()) {
                ((InventoryChangeTracker) this.first).stopListenForMajorInventoryChanges(this);
                ((InventoryChangeTracker) this.second).stopListenForMajorInventoryChanges(this);
            }
        }
    }

    @Override
    public DefaultedList<ItemStack> getInventoryLithium() {
        return this.doubleStackList;
    }

    @Override
    public void setInventoryLithium(DefaultedList<ItemStack> inventory) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void handleInventoryContentModified(Inventory inventory) {
        this.emitContentModified();
    }

    @Override
    public void handleInventoryRemoved(Inventory inventory) {
        this.emitRemoved();
    }

    @Override
    public boolean handleComparatorAdded(Inventory inventory) {
        this.emitFirstComparatorAdded();
        return this.inventoryChangeListeners == null || this.inventoryChangeListeners.isEmpty();
    }

    @Override
    public void onComparatorAdded(Direction direction, int offset) {
        throw new UnsupportedOperationException("Call onComparatorAdded(Direction direction, int offset) on the inventory half only!");
    }

    @Override
    public boolean hasAnyComparatorNearby() {
        return ((ComparatorTracker) this.first).hasAnyComparatorNearby() || ((ComparatorTracker) this.second).hasAnyComparatorNearby();
    }
}
