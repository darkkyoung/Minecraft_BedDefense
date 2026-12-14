package com.darkkyoung.beddefense.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-authorized menu snapshot; client controls use the existing validated commands. */
public record ChallengeScreenPayload(int page,String difficulty,boolean resetTime,boolean resetInventory,
        int period,boolean customPeriod,long day,long elapsed,String reason,boolean manualRaid) implements CustomPacketPayload {
    public static final int HOME=0, SETUP=1, RUNNING=2, WON=3, LOST=4;
    public static final Type<ChallengeScreenPayload> TYPE=new Type<>(Identifier.fromNamespaceAndPath("beddefense","challenge_screen_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf,ChallengeScreenPayload> CODEC=StreamCodec.ofMember(
        ChallengeScreenPayload::write,ChallengeScreenPayload::read);
    private void write(RegistryFriendlyByteBuf b){
        b.writeVarInt(page);b.writeUtf(difficulty,32);b.writeBoolean(resetTime);b.writeBoolean(resetInventory);
        b.writeVarInt(period);b.writeBoolean(customPeriod);b.writeVarLong(day);b.writeVarLong(elapsed);
        b.writeUtf(reason,512);b.writeBoolean(manualRaid);
    }
    private static ChallengeScreenPayload read(RegistryFriendlyByteBuf b){
        return new ChallengeScreenPayload(b.readVarInt(),b.readUtf(32),b.readBoolean(),b.readBoolean(),
            b.readVarInt(),b.readBoolean(),b.readVarLong(),b.readVarLong(),b.readUtf(512),b.readBoolean());
    }
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
