package me.jellysquid.mods.lithium.common.block.entity.inventory_change_tracking;

import net.minecraft.inventory.Inventory;

public interface InventoryChangeListener {
    void handleInventoryContentModified(Inventory inventory);

    void handleInventoryRemoved(Inventory inventory);

    /**
     * Propagates an update (comparator added in inventory range)
     *
     * @param inventory the inventory the update is coming from
     * @return Whether the listener unsubscribes due to this update
     */
    boolean handleComparatorAdded(Inventory inventory);
}
