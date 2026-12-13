package com.darkkyoung.beddefense;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaidScheduleTest {
    @Test void scheduledDaysAndManual(){
        for(int period:new int[]{1,3,5,10}){
            for(int day=1;day<=100;day++){
                assertEquals(day%period==0,RaidSchedule.automatic(period,day));
                assertEquals(day,RaidSchedule.roster(day,period,100));
            }
        }
        for(int day=1;day<=100;day++)assertFalse(RaidSchedule.automatic(0,day));
        assertFalse(RaidSchedule.automatic(1,101));
        assertTrue(RaidSchedule.automatic(-1,2));
        assertEquals(7,RaidSchedule.roster(3,-1,3));
    }
    @Test void periodPersistedAndOldSaveRetainsStride(){
        var challenge=new ChallengeData();
        assertTrue(challenge.start(0,0,ChallengeData.PROFILE_NORMAL_264,3));
        var encoded=ChallengeData.CODEC.encodeStart(JsonOps.INSTANCE,challenge).getOrThrow().getAsJsonObject();
        assertEquals(3,ChallengeData.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().raidPeriod());
        encoded.remove("raid_period");
        assertEquals(-1,ChallengeData.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().raidPeriod());
        assertFalse(new ChallengeData().start(0,0,5,2));
    }
    @Test void nightlyDecisionSurvivesReloadEvenWithoutNormalRaid(){
        var night=new HorrorNight();night.decidedDay=2;
        var encoded=HorrorNight.CODEC.encodeStart(JsonOps.INSTANCE,night).getOrThrow();
        assertEquals(2,HorrorNight.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().decidedDay);
    }
}
