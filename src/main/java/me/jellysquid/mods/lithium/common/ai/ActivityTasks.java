package me.jellysquid.mods.lithium.common.ai;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Activity;
import net.minecraft.entity.ai.brain.task.Task;

import java.util.ArrayList;
import java.util.Collection;

/**
 * The tasks of a brain that belong to the same priority and activity.
 */
public final class ActivityTasks<E extends LivingEntity> {
    public final Activity activity;
    public final ArrayList<Task<? super E>> tasks;
    public boolean isPossible;

    public ActivityTasks(Activity activity, Collection<Task<? super E>> tasks, boolean isPossible) {
        this.activity = activity;
        this.tasks = new ArrayList<>(tasks);
        this.isPossible = isPossible;
    }
}
