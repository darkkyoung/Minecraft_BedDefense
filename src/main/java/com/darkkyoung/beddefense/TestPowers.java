package com.darkkyoung.beddefense;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Self-only operator testing tool, not an unrestricted player cheat. */
public final class TestPowers {
    static final int AMPLIFIER=254; // Displayed effect level 255.
    private TestPowers(){}
    public static int enable(ServerPlayer player){
        for(var effect:List.of(MobEffects.STRENGTH,MobEffects.REGENERATION,MobEffects.RESISTANCE))
            player.addEffect(new MobEffectInstance(effect,-1,AMPLIFIER,false,false,true));
        player.sendSystemMessage(Component.literal("§a무적 효과 적용: 힘 255 · 재생 255 · 저항 255 (무한)"));
        return 1;
    }
    public static int disable(ServerPlayer player){
        for(var effect:List.of(MobEffects.STRENGTH,MobEffects.REGENERATION,MobEffects.RESISTANCE)){
            var current=player.getEffect(effect);
            if(current!=null&&current.getAmplifier()==AMPLIFIER&&current.getDuration()==-1)player.removeEffect(effect);
        }
        player.sendSystemMessage(Component.literal("§e무적 효과 해제"));
        return 1;
    }
}
