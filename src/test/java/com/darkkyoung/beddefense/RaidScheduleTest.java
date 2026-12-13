package com.darkkyoung.beddefense;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaidScheduleTest {
    @Test void scheduledDaysAndManual(){
        for(int period=1;period<=100;period++){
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
        assertTrue(new ChallengeData().start(0,0,5,2));
        assertFalse(new ChallengeData().start(0,0,5,0));
        assertFalse(new ChallengeData().start(0,0,5,101));
    }
    @Test void customPeriodClampsAndValidatesDeltas(){
        assertEquals(1,RaidSchedule.adjust(3,-10));
        assertEquals(100,RaidSchedule.adjust(96,10));
        assertEquals(7,RaidSchedule.adjust(6,1));
        assertTrue(RaidSchedule.validDelta(-10));
        assertTrue(RaidSchedule.validDelta(5));
        assertFalse(RaidSchedule.validDelta(2));
        assertFalse(RaidSchedule.preset(7));
    }
    @Test void nightlyDecisionSurvivesReloadEvenWithoutNormalRaid(){
        var night=new HorrorNight();night.decidedDay=2;
        var encoded=HorrorNight.CODEC.encodeStart(JsonOps.INSTANCE,night).getOrThrow();
        assertEquals(2,HorrorNight.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().decidedDay);
    }
}
