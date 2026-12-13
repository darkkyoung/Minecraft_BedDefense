package com.darkkyoung.beddefense;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Mutated only on the server thread, in the same saved record as the nightly raid decision. */
final class HorrorNight {
    static final int DECISION_TICK = 13142;
    static final int THRESHOLD = 3;

    record Sleep(int evaluated, int streak, int rested) {
        static final Sleep EMPTY = new Sleep(0, 0, 0);
        static final Codec<Sleep> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("day").forGetter(Sleep::evaluated),
            Codec.INT.fieldOf("streak").forGetter(Sleep::streak),
            Codec.INT.fieldOf("rested").forGetter(Sleep::rested)
        ).apply(i, Sleep::new));

        Sleep evaluate(int day) {
            if (day <= evaluated) return this;
            return new Sleep(day, rested == day ? 0 : (evaluated == day - 1 ? streak : 0) + 1, rested);
        }

        Sleep rest(int day) {
            if (day <= rested) return this;
            return new Sleep(evaluated, 0, day);
        }
    }

    static final Codec<HorrorNight> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT.fieldOf("wave").forGetter(s -> s.wave),
        Codec.unboundedMap(Codec.STRING, Sleep.CODEC).fieldOf("sleep").forGetter(s -> Map.copyOf(s.sleep)),
        Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("prey").forGetter(s -> Map.copyOf(s.prey)),
        Codec.INT.optionalFieldOf("decided_day",0).forGetter(s -> s.decidedDay)
    ).apply(i, HorrorNight::new));

    int wave;
    int decidedDay;
    private final Map<String, Sleep> sleep;
    private final Map<String, Integer> prey;

    HorrorNight() { this(0, Map.of(), Map.of(),0); }
    private HorrorNight(int wave, Map<String, Sleep> sleep, Map<String, Integer> prey,int decidedDay) {
        this.decidedDay=decidedDay;
        this.wave = wave;
        this.sleep = new HashMap<>(sleep);
        this.prey = new HashMap<>(prey);
    }

    int evaluate(UUID player, int day) {
        return sleep.compute(player.toString(), (key, previous) ->
            (previous == null ? Sleep.EMPTY : previous).evaluate(day)).streak;
    }
    boolean rest(UUID player, int day) {
        String key = player.toString();
        Sleep previous = sleep.getOrDefault(key, Sleep.EMPTY);
        if (previous.rested >= day) return false;
        sleep.put(key, previous.rest(day));
        if (wave == day) prey.remove(key);
        return true;
    }
    void start(int day, Iterable<UUID> players) {
        prey.clear();
        players.forEach(player -> prey.put(player.toString(), 0));
        wave = day;
    }
    boolean targets(UUID player, int day) { return wave == day && prey.containsKey(player.toString()); }
    boolean needs(UUID player, int day, int slot) {
        return targets(player, day) && (prey.get(player.toString()) & slot) == 0;
    }
    void spawned(UUID player, int slot) { prey.computeIfPresent(player.toString(), (key, mask) -> mask | slot); }
    void end() { wave = 0; prey.clear(); }
}
