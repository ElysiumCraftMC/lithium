package me.jellysquid.mods.lithium.mixin.collections.entity_ticking;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.entity.Entity;
import net.minecraft.world.EntityList;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityList.class)
public class EntityListMixin {
    @Shadow
    private @Nullable Int2ObjectMap<Entity> iterating;

    @Shadow
    private Int2ObjectMap<Entity> entities;

    @Shadow
    private Int2ObjectMap<Entity> temp;

    /**
     * @author 2No2Name
     * @reason avoid slow iteration, allocate instead
     */
    @Inject(method = "ensureSafe()V", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;clear()V", remap = false), cancellable = true)
    private void cloneInsteadOfCopy(CallbackInfo ci) {
        if (this.iterating == this.entities && this.entities instanceof Int2ObjectLinkedOpenHashMap<Entity> map) {
            this.temp = this.entities;
            this.entities = map.clone();
            ci.cancel();
        }
    }
}
