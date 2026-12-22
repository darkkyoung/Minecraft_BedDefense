package com.darkkyoung.beddefense.mixin;

import com.darkkyoung.beddefense.client.HorrorCues;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class HorrorPostMixin {
    // A cinematic grip hides only rendered hands/items, never changes inventory or gameplay.
    @Inject(method="renderItemInHand",at=@At("HEAD"),cancellable=true)
    private void beddefense$hideHeldItems(CallbackInfo ci) {
        if(HorrorCues.captor()!=null)ci.cancel();
    }

    @Inject(method="update",at=@At("TAIL"))
    private void beddefense$signal(DeltaTracker delta, CallbackInfo ci) {
        if (HorrorCues.monochrome())
            ((GameRenderer)(Object)this).getRequestedPostEffects().add(HorrorCues.MONO);
    }
}
