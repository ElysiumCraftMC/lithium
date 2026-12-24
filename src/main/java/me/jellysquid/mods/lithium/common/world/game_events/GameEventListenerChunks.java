package me.jellysquid.mods.lithium.common.world.game_events;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

public interface GameEventListenerChunks {
    /**
     * @return the positions of all loaded chunks that may contain game event listeners
     */
    LongOpenHashSet getGameEventListenerChunks();
}
