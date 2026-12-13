package com.darkkyoung.beddefense.mixin;

import com.darkkyoung.beddefense.client.HorrorCues;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HorrorHudMixin {
    @Inject(method={"extractHotbarAndDecorations","extractCrosshair","extractChat","extractOverlayMessage","extractSelectedItemName"},at=@At("HEAD"),cancellable=true)
    private void beddefense$hideDuringGrip(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (HorrorCues.captor()!=null) ci.cancel();
    }
}
