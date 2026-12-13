package com.darkkyoung.beddefense.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record HorrorPayload(int phase, int entityId, int ticks) implements CustomPacketPayload {
    public static final int CLEAR = 0, OMEN = 1, GRIP = 2, HIT = 3, PURSUIT = 4, FALL = 5, BREACH = 6, ECHO = 7;
    public static final Type<HorrorPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("beddefense", "sleepless_effect"));
    public static final StreamCodec<RegistryFriendlyByteBuf,HorrorPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, HorrorPayload::phase, ByteBufCodecs.VAR_INT, HorrorPayload::entityId,
        ByteBufCodecs.VAR_INT, HorrorPayload::ticks, HorrorPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
