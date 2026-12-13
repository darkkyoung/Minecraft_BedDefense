package com.darkkyoung.beddefense.mixin;

import com.darkkyoung.beddefense.SleeplessMob;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class HorrorMovementMixin {
    @Shadow public ServerPlayer player;
    @Inject(method="handleMovePlayer", at=@At("HEAD"), cancellable=true)
    private void beddefense$grip(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        // The method's main-thread gate runs after HEAD. Never inspect the world/map off-thread.
        if (((net.minecraft.server.level.ServerLevel)player.level()).getServer().isSameThread()
                && packet.hasPosition() && SleeplessMob.locksMovement(player)) ci.cancel();
    }
}
