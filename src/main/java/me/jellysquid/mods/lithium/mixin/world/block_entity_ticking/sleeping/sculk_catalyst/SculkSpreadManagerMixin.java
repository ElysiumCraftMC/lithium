package me.jellysquid.mods.lithium.mixin.world.block_entity_ticking.sleeping.sculk_catalyst;

import me.jellysquid.mods.lithium.common.block.entity.CursorListener;
import net.minecraft.block.entity.SculkSpreadManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SculkSpreadManager.class)
public class SculkSpreadManagerMixin implements CursorListener.Provider {
    private CursorListener cursorListener;

    @Override
    public void setCursorListener(CursorListener listener) {
        this.cursorListener = listener;
    }

    @Inject(method = "addCursor", at = @At("RETURN"))
    private void notifyCursorListener(SculkSpreadManager.Cursor cursor, CallbackInfo ci) {
        if (this.cursorListener != null) {
            this.cursorListener.onCursorAdded();
        }
    }
}
