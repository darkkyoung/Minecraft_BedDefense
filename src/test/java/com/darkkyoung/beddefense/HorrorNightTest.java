package com.darkkyoung.beddefense;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HorrorNightTest {
    @Test void oneVisitorWithNoConsecutiveRepeat(){
        for(int i=0;i<4;i++)assertEquals(HorrorKind.values()[i],HorrorNight.choose(i+3,-1,0));
        for(int prev=0;prev<4;prev++){
            var seen=java.util.EnumSet.noneOf(HorrorKind.class);
            for(int roll=0;roll<12;roll++){
                var kind=HorrorNight.choose(7,prev,roll);
                assertNotEquals(HorrorKind.values()[prev],kind);
                seen.add(kind);
            }
            assertEquals(3,seen.size());
        }
        var night=new HorrorNight();
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();
        for(int day=1;day<=3;day++){night.evaluate(a,day);night.evaluate(b,day);}
        night.start(3,List.of(a,b));
        assertEquals(HorrorKind.WATCHER,night.visitor());
        assertTrue(night.spawnAt()>=HorrorNight.DECISION_TICK+HorrorNight.FIRST_MIN_DELAY);
        assertTrue(night.spawnAt()<=HorrorNight.DECISION_TICK+HorrorNight.FIRST_MAX_DELAY);
        assertFalse(night.ready(a,3,night.spawnAt()-1));
        assertTrue(night.ready(a,3,night.spawnAt()));
        assertFalse(night.needs(a,3,2));
        night.spawned(a,1);
        assertFalse(night.ready(a,3,night.spawnAt()+400));
        assertTrue(night.complete(a,3,HorrorKind.WATCHER));
        assertFalse(night.targets(a,3));
        assertTrue(night.targets(b,3));
        assertEquals(3,night.wave);
        night.end();
        night.evaluate(a,4);night.start(4,List.of(a));
        assertEquals(HorrorKind.CRAWLER,night.visitor());
        assertTrue(night.spawnAt()>=HorrorNight.DECISION_TICK+HorrorNight.MIN_DELAY);
        assertTrue(night.spawnAt()<=HorrorNight.DECISION_TICK+HorrorNight.MAX_DELAY);
        int delay=night.spawnAt()-HorrorNight.DECISION_TICK;
        night.scheduleFrom(HorrorNight.DECISION_TICK+80);
        assertEquals(HorrorNight.DECISION_TICK+80+delay,night.spawnAt());
    }
    @Test void lateRandomRollIsIndependentOfSleepAndPersists(){
        var night=new HorrorNight();
        UUID player=UUID.randomUUID();
        assertFalse(night.rollLate(10,0));
        assertTrue(night.rollLate(11,19));
        assertTrue(night.rollLate(11,99));
        assertFalse(night.rollLate(12,20));
        assertFalse(night.rollLate(12,0));
        assertTrue(night.rollLate(13,0));
        night.rest(player,13);
        assertEquals(0,night.evaluate(player,13));
        night.start(13,List.of(player));
        assertTrue(night.targets(player,13));
        assertTrue(night.randomNight(13));
        var loaded=HorrorNight.CODEC.parse(JsonOps.INSTANCE,HorrorNight.CODEC.encodeStart(JsonOps.INSTANCE,night).getOrThrow()).getOrThrow();
        assertTrue(loaded.randomNight(13));
        assertTrue(loaded.rollLate(13,99));
        assertFalse(loaded.rollLate(12,0));
        assertTrue(loaded.targets(player,13));
        assertTrue(loaded.spawnAt()>=HorrorNight.DECISION_TICK+HorrorNight.MIN_DELAY);
        assertTrue(loaded.spawnAt()<=HorrorNight.DECISION_TICK+HorrorNight.MAX_DELAY);
    }
    @Test void spawnSearchExpandsAfterFailure(){
        assertEquals(new HorrorManager.SearchBand(15,25,4),HorrorManager.searchBand(0));
        assertEquals(new HorrorManager.SearchBand(15,25,4),HorrorManager.searchBand(199));
        assertEquals(new HorrorManager.SearchBand(12,32,6),HorrorManager.searchBand(200));
        assertEquals(new HorrorManager.SearchBand(10,40,8),HorrorManager.searchBand(600));
    }
    @Test void legacySecondSlotCannotSpawnAnother(){
        UUID a=UUID.randomUUID();
        JsonObject old=new JsonObject();old.addProperty("wave",3);
        old.add("sleep",new JsonObject());
        JsonObject prey=new JsonObject();prey.addProperty(a.toString(),2);old.add("prey",prey);
        var night=HorrorNight.CODEC.parse(JsonOps.INSTANCE,old).getOrThrow();
        assertFalse(night.needs(a,3,1));
        assertFalse(night.needs(a,3,2));
    }
    @Test void thirdConsecutiveNightAndNoDoubleCount() {
        UUID player = UUID.randomUUID(), teammate = UUID.randomUUID();
        HorrorNight night = new HorrorNight();
        assertEquals(1, night.evaluate(player, 1));
        assertEquals(1, night.evaluate(player, 1));
        assertEquals(2, night.evaluate(player, 2));
        assertEquals(HorrorNight.THRESHOLD, night.evaluate(player, 3));
        assertEquals(1, night.evaluate(teammate, 3), "late joiner does not inherit co-op stacks");
        assertEquals(1, night.evaluate(player, 5), "missing a whole day breaks the consecutive streak");
    }

    @Test void resetByFullSleepBeforeOrAfterTheNightDecision() {
        UUID player = UUID.randomUUID();
        HorrorNight night = new HorrorNight();
        assertEquals(1, night.evaluate(player, 1));
        assertTrue(night.rest(player, 2));
        assertEquals(0, night.evaluate(player, 2));
        assertEquals(1, night.evaluate(player, 3));
        assertEquals(2, night.evaluate(player, 4));
        assertEquals(3, night.evaluate(player, 5));
        night.start(5, List.of(player));
        assertTrue(night.rest(player, 5));
        assertFalse(night.targets(player, 5));
        assertFalse(night.rest(player, 5));
        assertEquals(1, night.evaluate(player, 6));
    }

    @Test void horrorNightAndSpawnSlotsSurviveReloadWithoutRaiderCharges() {
        UUID player = UUID.randomUUID();
        RaidStateData data = new RaidStateData();
        for (int day = 1; day <= 3; day++) data.horror().evaluate(player, day);
        data.launchHorror(3, List.of(player));
        data.horror().spawned(player, 1);
        var encoded = RaidStateData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        var loaded = RaidStateData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(3, loaded.lastRaidDay());
        assertFalse(loaded.active());
        assertFalse(loaded.horror().needs(player, 3, 1));
        assertFalse(loaded.horror().needs(player, 3, 2));
        assertEquals(data.horror().visitor(),loaded.horror().visitor());
        assertEquals(data.horror().spawnAt(),loaded.horror().spawnAt());
        assertEquals(0, loaded.remaining());
        assertTrue(loaded.settleMorning().isEmpty());
        assertThrows(IllegalStateException.class, () -> loaded.launch(3, List.of()));
        loaded.resetForNewRun();
        assertEquals(0, loaded.horror().wave);
        assertEquals(1, loaded.horror().evaluate(player, 1));
    }

    @Test void alpha15SavesDoNotChangeBehaviorMidRun() {
        var current = new ChallengeData();
        current.start(0, 0, ChallengeData.PROFILE_NORMAL_264);
        assertTrue(current.sleeplessHorror());
        JsonObject prior = ChallengeData.CODEC.encodeStart(JsonOps.INSTANCE, current).getOrThrow().getAsJsonObject();
        prior.remove("sleepless_horror");
        var migrated = ChallengeData.CODEC.parse(JsonOps.INSTANCE, prior).getOrThrow();
        assertFalse(migrated.sleeplessHorror());
        assertEquals(ChallengeData.PROFILE_NORMAL_264, migrated.raidProfile());
        assertEquals(RaidManager.BEDTIME_TICK, HorrorManager.raidStart(false));
        assertTrue(HorrorManager.raidStart(true) >= RaidManager.BEDTIME_TICK + 100);
    }
}
