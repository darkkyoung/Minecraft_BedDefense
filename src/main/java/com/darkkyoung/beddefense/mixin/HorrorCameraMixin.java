package com.darkkyoung.beddefense.mixin;

import com.darkkyoung.beddefense.client.HorrorCues;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class HorrorCameraMixin {
    @Shadow protected abstract void setRotation(float yaw,float pitch);
    @Shadow protected abstract void setPosition(Vec3 pos);

    @Inject(method="calculateFov",at=@At("RETURN"),cancellable=true)
    private void beddefense$zoom(float partial,CallbackInfoReturnable<Float> ci) {
        if (HorrorCues.full()) ci.setReturnValue(HorrorCues.fov(ci.getReturnValue(),partial));
    }

    // Camera-only framing, never edit the local player's rotation or server position.
    @Inject(method="alignWithEntity",at=@At("TAIL"))
    private void beddefense$frame(float partial,CallbackInfo ci) {
        Camera camera=(Camera)(Object)this;
        var mob=HorrorCues.captor();
        if (mob != null) {
            Vec3 pos=camera.position();
            var raised=pos.add(0,.27*HorrorCues.zoom(partial),0);
            if (mob.level().getBlockState(net.minecraft.core.BlockPos.containing(raised)).isAir()) {
                pos=raised;
                setPosition(pos);
            }
            Vec3 diff=mob.getPosition(partial).add(0,2.12*mob.getScale(),0).subtract(pos);
            setRotation((float)Math.toDegrees(Math.atan2(-diff.x,diff.z)),
                (float)-Math.toDegrees(Math.atan2(diff.y,diff.horizontalDistance())));
        } else {
            float jolt=HorrorCues.jolt();
            if (jolt!=0) setRotation(camera.yRot()+jolt*.22f,Math.clamp(camera.xRot()+jolt,-90,90));
        }
    }
}
