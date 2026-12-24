package me.jellysquid.mods.lithium.common.block.entity;

/**
 * Notified when a sculk charge cursor is added to a {@link net.minecraft.block.entity.SculkSpreadManager}.
 */
@FunctionalInterface
public interface CursorListener {
    void onCursorAdded();

    interface Provider {
        void setCursorListener(CursorListener listener);
    }
}
