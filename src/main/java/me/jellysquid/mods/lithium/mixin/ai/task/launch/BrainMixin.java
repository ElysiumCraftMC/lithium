package me.jellysquid.mods.lithium.mixin.ai.task.launch;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import me.jellysquid.mods.lithium.common.ai.ActivityTasks;
import me.jellysquid.mods.lithium.common.util.collections.MaskedList;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Activity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleState;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.task.Task;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.annotation.Debug;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.util.*;
import java.util.function.Supplier;

@Mixin(Brain.class)
public class BrainMixin<E extends LivingEntity> {

    @Shadow
    @Final
    private Map<Integer, Map<Activity, Set<Task<? super E>>>> tasks;

    @Shadow
    @Final
    private Set<Activity> possibleActivities;

    @Unique
    private ArrayList<ActivityTasks<E>> tasksInOrder;
    @Unique
    private MaskedList<Task<? super E>> runningTasks;

    private void onTasksChanged() {
        this.runningTasks = null;
        this.tasksInOrder = null;
    }

    private void initTasksInOrder() {
        this.tasksInOrder = new ArrayList<>();
        for (Map<Activity, Set<Task<? super E>>> map : this.tasks.values()) {
            for (Map.Entry<Activity, Set<Task<? super E>>> entry : map.entrySet()) {
                Activity activity = entry.getKey();
                this.tasksInOrder.add(new ActivityTasks<>(activity, entry.getValue(), this.possibleActivities.contains(activity)));
            }
        }
    }

    private ArrayList<ActivityTasks<E>> getTasksInOrder() {
        if (this.tasksInOrder == null) {
            this.initTasksInOrder();
        }
        return this.tasksInOrder;
    }

    private MaskedList<Task<? super E>> getCurrentlyRunningTasks() {
        if (this.runningTasks == null) {
            this.initCurrentlyRunningTasks();
        }
        return this.runningTasks;
    }

    private void initCurrentlyRunningTasks() {
        MaskedList<Task<? super E>> list = new MaskedList<>(new ObjectArrayList<>(), false);

        for (Map<Activity, Set<Task<? super E>>> map : this.tasks.values()) {
            for (Set<Task<? super E>> set : map.values()) {
                for (Task<? super E> task : set) {
                    list.addOrSet(task, task.getStatus() == Task.Status.RUNNING);
                }
            }
        }
        this.runningTasks = list;
    }

    /**
     * @author 2No2Name
     * @reason use optimized cached collection
     */
    @Overwrite
    private void startTasks(ServerWorld world, E entity) {
        long startTime = world.getTime();
        //Starting a task can change the possible activities. Like in vanilla, this affects all following activity task sets.
        for (ActivityTasks<E> activityTasks : this.getTasksInOrder()) {
            if (!activityTasks.isPossible) {
                continue;
            }
            for (Task<? super E> task : activityTasks.tasks) {
                if (task.getStatus() == Task.Status.STOPPED) {
                    task.tryStarting(world, entity, startTime);
                }
            }
        }
    }

    /**
     * @author 2No2Name
     * @reason use optimized cached collection
     */
    @Overwrite
    @Deprecated
    @Debug
    public List<Task<? super E>> getRunningTasks() {
        return this.getCurrentlyRunningTasks();
    }


    @Inject(
            method = "<init>(Ljava/util/Collection;Ljava/util/Collection;Lcom/google/common/collect/ImmutableList;Ljava/util/function/Supplier;)V",
            at = @At("RETURN")
    )
    private void reinitializeBrainCollections(Collection<?> memories, Collection<?> sensors, ImmutableList<?> memoryEntries, Supplier<?> codecSupplier, CallbackInfo ci) {
        this.onTasksChanged();
    }

    @Inject(
            method = "setTaskList(Lnet/minecraft/entity/ai/brain/Activity;Lcom/google/common/collect/ImmutableList;Ljava/util/Set;Ljava/util/Set;)V",
            at = @At("RETURN")
    )
    private void reinitializeTasksSorted(Activity activity, ImmutableList<? extends Pair<Integer, ? extends Task<?>>> indexedTasks, Set<Pair<MemoryModuleType<?>, MemoryModuleState>> requiredMemories, Set<MemoryModuleType<?>> forgettingMemories, CallbackInfo ci) {
        this.onTasksChanged();
    }

    @Inject(
            method = "clear()V",
            at = @At("RETURN")
    )
    private void reinitializeTasksSorted(CallbackInfo ci) {
        this.onTasksChanged();
    }

    @Inject(
            method = "resetPossibleActivities(Lnet/minecraft/entity/ai/brain/Activity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Set;add(Ljava/lang/Object;)Z",
                    shift = At.Shift.AFTER
            )
    )
    private void onPossibleActivitiesChanged(Activity except, CallbackInfo ci) {
        if (this.tasksInOrder != null) {
            for (ActivityTasks<E> activityTasks : this.tasksInOrder) {
                activityTasks.isPossible = this.possibleActivities.contains(activityTasks.activity);
            }
        }
    }


    @Inject(
            method = "stopAllTasks",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/ai/brain/task/Task;stop(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/LivingEntity;J)V"
            ),
            locals = LocalCapture.CAPTURE_FAILHARD
    )
    private void removeStoppedTask(ServerWorld world, E entity, CallbackInfo ci, long l, Iterator<?> it, Task<? super E> task) {
        if (this.runningTasks != null) {
            this.runningTasks.setVisible(task, false);
        }
    }

    @Inject(
            method = "updateTasks",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/ai/brain/task/Task;tick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/LivingEntity;J)V",
                    shift = At.Shift.AFTER
            ),
            locals = LocalCapture.CAPTURE_FAILHARD
    )
    private void removeTaskIfStopped(ServerWorld world, E entity, CallbackInfo ci, long l, Iterator<?> it, Task<? super E> task) {
        if (this.runningTasks != null && task.getStatus() != Task.Status.RUNNING) {
            this.runningTasks.setVisible(task, false);
        }
    }

    @ModifyVariable(
            method = "startTasks",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/ai/brain/task/Task;tryStarting(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/LivingEntity;J)Z",
                    shift = At.Shift.AFTER
            )
    )
    private Task<? super E> addStartedTasks(Task<? super E> task) {
        if (this.runningTasks != null && task.getStatus() == Task.Status.RUNNING) {
            this.runningTasks.setVisible(task, true);
        }
        return task;
    }
}