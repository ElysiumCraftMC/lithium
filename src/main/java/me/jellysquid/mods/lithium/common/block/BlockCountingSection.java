package me.jellysquid.mods.lithium.common.block;

public interface BlockCountingSection {
    /**
     * @return false if no block in this section matches the predicate, true if there may be such blocks
     */
    boolean mayContainAny(TrackedBlockStatePredicate trackedBlockStatePredicate);
}
