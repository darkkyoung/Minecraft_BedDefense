package com.darkkyoung.beddefense;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HorrorNightTest {
    @Test void twoDistinctVisitorsPerNightAndAllFourAcrossTwoNights() {
        var kinds=java.util.EnumSet.noneOf(HorrorKind.class);
        for (int day=3;day<=6;day++) {
            var first=HorrorKind.visitor(day,1);
            var second=HorrorKind.visitor(day,2);
            assertNotEquals(first,second);
            if(day<=4){kinds.add(first);kinds.add(second);}
            assertEquals(first,HorrorKind.visitor(day+4,1));
            assertEquals(second,HorrorKind.visitor(day+4,2));
        }
        assertEquals(java.util.EnumSet.allOf(HorrorKind.class),kinds);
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
        assertTrue(loaded.horror().needs(player, 3, 2));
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
