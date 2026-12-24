package me.jellysquid.mods.lithium.common.block.entity;

public interface SleepingHopper {

    /**
     * Sleeping hoppers do not know their last tick time. By default, transfers into them assume that the transferring
     * hopper was already ticked in this game tick. Must be called before comparing the last tick times when it was not,
     * which happens when an item entity is pushed into the transferring hopper before the hopper is ticked.
     */
    void lithium$handleTransferFromHopperBeforeItsTick();
}
