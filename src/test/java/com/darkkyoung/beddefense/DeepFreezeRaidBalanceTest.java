package com.darkkyoung.beddefense;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeepFreezeRaidBalanceTest {
    @Test void allDaysAllRollsPreserveCountsCaptainAndDeterminism(){
        for(int profile=5;profile<=7;profile++){
            for(int day=1;day<=100;day++){
                int low=profile==5?RaidManager.totalForDay(day):profile==6?NormalRaidBalance.minForDay(day):HardRaidBalance.minForDay(day);
                int high=profile==5?low:profile==6?NormalRaidBalance.maxForDay(day):HardRaidBalance.maxForDay(day);
                for(int total=low;total<=high;total++){
                    var a=DeepFreezeRaidBalance.roster(profile,day,total);
                    assertEquals(total,a.size());
                    assertEquals(a,DeepFreezeRaidBalance.roster(profile,day,total));
                    if(day%10==0)assertEquals(HardRaidBalance.captainType(day),a.getLast());
                }
            }
        }
    }
    @Test void easyRetainsFirstNightAndGetsDiverseLateGame(){
        assertEquals(List.of("minecraft:zombie","minecraft:zombie","minecraft:zombie","minecraft:zombie","minecraft:zombie"),
            DeepFreezeRaidBalance.roster(5,1,5));
        for(int profile=5;profile<=7;profile++){
            var a=DeepFreezeRaidBalance.roster(profile,100,profile==5?80:profile==6?93:107);
            assertTrue(a.contains("minecraft:frostbite"));
            assertTrue(a.contains("minecraft:bogged"));
            assertTrue(a.contains("minecraft:parched"));
            assertTrue(a.contains("minecraft:breeze"));
            assertTrue(a.contains(DeepFreezeRaidBalance.BABY_FROSTBITE));
            assertTrue(new HashSet<>(a).size()>=15);
        }
    }
    @Test void newProfilesDoNotReplaceOldAndHardSpeedNoLongerInverts(){
        var old=new ChallengeData();assertTrue(old.start(1,0,ChallengeData.PROFILE_HARD_V2));
        assertFalse(old.deepFreezeProfile());
        var current=new ChallengeData();assertTrue(current.start(1,0,ChallengeData.PROFILE_HARD_264));
        assertTrue(current.deepFreezeProfile());assertTrue(current.randomizedHardRaidProfile());
        for(int day=51;day<=100;day++){
            for(int i=0;i<125;i++){
                assertEquals(2,DeepFreezeRaidBalance.speedAmplifier("minecraft:frostbite",day,i,true,false));
                assertEquals(2,DeepFreezeRaidBalance.speedAmplifier("minecraft:bogged",day,i,true,false));
                assertEquals(-1,DeepFreezeRaidBalance.speedAmplifier(DeepFreezeRaidBalance.BABY_FROSTBITE,day,i,true,false));
            }
        }
    }
    @Test void conversionPreservesRaidCountAndOwnership(){
        RaidStateData state=new RaidStateData();
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();
        var record=new RaidStateData.Raider(RaidStateData.OVERWORLD,"owner",25,25);
        state.track(a,record);
        assertTrue(state.transfer(a,b));assertFalse(state.isRaider(a));assertEquals(record,state.raider(b));
        state.remove(a);assertEquals(1,state.remaining());
        assertFalse(state.transfer(UUID.randomUUID(),a));
        assertEquals(1,state.settleMorning().get("owner"));
    }
}
