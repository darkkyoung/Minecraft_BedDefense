package com.darkkyoung.beddefense.mixin;

import com.darkkyoung.beddefense.client.HorrorCues;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class HorrorClientMovementMixin {
    @Inject(method="applyInput", at=@At("TAIL"))
    private void beddefense$gripInput(CallbackInfo ci) {
        if (!HorrorCues.movementLocked()) return;
        LocalPlayer player = (LocalPlayer)(Object)this;
        player.xxa = player.zza = 0;
        player.setJumping(false);
        player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
    }
}
