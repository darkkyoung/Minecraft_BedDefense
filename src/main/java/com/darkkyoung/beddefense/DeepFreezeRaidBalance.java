package com.darkkyoung.beddefense;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** 26.4-only, saved per-run roster overlay. Never increases the nightly draw. */
public final class DeepFreezeRaidBalance {
    public static final String BABY_FROSTBITE="beddefense:baby_frostbite";
    private static final String Z="minecraft:zombie", S="minecraft:skeleton", P="minecraft:pillager";
    private DeepFreezeRaidBalance(){}
    public static boolean active(int profile){
        return profile>=ChallengeData.PROFILE_EASY_264 && profile<=ChallengeData.PROFILE_HARD_264;
    }
    public static int siegeProfile(int profile){
        return switch(profile){
            case ChallengeData.PROFILE_EASY_264 -> ChallengeData.PROFILE_EASY;
            case ChallengeData.PROFILE_NORMAL_264 -> ChallengeData.PROFILE_NORMAL_V2;
            case ChallengeData.PROFILE_HARD_264 -> ChallengeData.PROFILE_HARD_V2;
            default -> profile;
        };
    }
    public static List<String> roster(int profile,int day,int total){
        if(!active(profile)||day<1||day>100||total<1||total>HardRaidBalance.MAX_ROSTER)
            throw new IllegalArgumentException("Invalid 26.4 raid roster");
        boolean easy=profile==ChallengeData.PROFILE_EASY_264,hard=profile==ChallengeData.PROFILE_HARD_264;
        ArrayList<String> result=new ArrayList<>(total);
        for(int i=0;i<total;i++)result.add(easy?RaidManager.mobForDay(day,i,total):
            hard?HardRaidBalance.mobForDay(day,i,total):NormalRaidBalance.mobForDay(day,i,total));
        int regular=total-(day%10==0?1:0);
        // Rare regular types missing from the old Easy roster.
        if(easy){
            add(result,regular,day,3,6,"minecraft:husk",Z);
            add(result,regular,day,12,5,"minecraft:drowned",Z);
            add(result,regular,day,20,4,"minecraft:cave_spider",Z);
            add(result,regular,day,30,5,"minecraft:stray",Z,S);
            add(result,regular,day,35,5,"minecraft:spider",Z);
            add(result,regular,day,45,5,S,Z);
            add(result,regular,day,50,3,"minecraft:creeper",Z);
            add(result,regular,day,55,3,HardRaidBalance.BABY_ZOMBIE,Z);
            add(result,regular,day,60,4,P,Z);
        }
        add(result,regular,day,easy?25:hard?5:15,easy?5:hard?8:6,"minecraft:frostbite",Z,"minecraft:husk");
        add(result,regular,day,easy?30:hard?10:20,easy?3:hard?5:4,"minecraft:bogged",S,Z,P);
        add(result,regular,day,easy?50:hard?15:30,easy?3:hard?4:3,"minecraft:parched",S,P,Z);
        add(result,regular,day,easy?60:hard?25:40,easy?2:hard?3:2,"minecraft:breeze",P,Z,S);
        add(result,regular,day,easy?80:hard?30:60,easy?1:hard?2:1,BABY_FROSTBITE,HardRaidBalance.BABY_ZOMBIE,"minecraft:frostbite",Z);
        return List.copyOf(result);
    }
    // Keep one of each source kind and never replace the last captain slot.
    private static void add(ArrayList<String> roster,int regular,int day,int first,int percent,String type,String... sources){
        if(day<first)return;
        int existing=0;
        for(int i=0;i<regular;i++)if(roster.get(i).equals(type))existing++;
        int wanted=Math.max(1,regular*percent/100)-existing;
        for(String source:sources){
            int count=0;
            for(int i=0;i<regular;i++)if(roster.get(i).equals(source))count++;
            for(int i=regular-1;i>=0&&wanted>0&&count>1;i--){
                if(roster.get(i).equals(source)){roster.set(i,type);count--;wanted--;}
            }
            if(wanted<=0)return;
        }
    }
    public static String speedRole(String type){
        return switch(type){
            case "minecraft:frostbite" -> Z;
            case "minecraft:bogged","minecraft:parched" -> S;
            default -> type;
        };
    }
    public static int speedAmplifier(String type,int day,int index,boolean hard,boolean normal){
        if(BABY_FROSTBITE.equals(type)||HardRaidBalance.BABY_ZOMBIE.equals(type))return -1;
        String role=speedRole(type);
        if(hard&&day>=51&&(RaidManager.speedAmplifier(role,day,index)==2||role.equals("minecraft:drowned")))return 2;
        return hard?HardRaidBalance.speedAmplifier(role,day,index):
            normal?NormalRaidBalance.speedAmplifier(role,day,index):RaidManager.speedAmplifier(role,day,index);
    }
    public static void configure(Mob mob,int day,int index,String type,boolean hard,boolean normal){
        if((BABY_FROSTBITE.equals(type)||HardRaidBalance.BABY_ZOMBIE.equals(type))&&mob instanceof Zombie z){
            z.setBaby(true);
            mob.removeEffect(MobEffects.SPEED);
            return;
        }
        int speed=speedAmplifier(type,day,index,hard,normal);
        if(speed>=0)mob.addEffect(new MobEffectInstance(MobEffects.SPEED,-1,speed,false,false));
    }
}
