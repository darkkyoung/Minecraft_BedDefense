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
        Codec.INT.optionalFieldOf("decided_day",0).forGetter(s -> s.decidedDay),
        Codec.INT.optionalFieldOf("visitor",-1).forGetter(s -> s.visitor),
        Codec.INT.optionalFieldOf("last_visitor",-1).forGetter(s -> s.lastVisitor),
        Codec.INT.optionalFieldOf("spawn_at",DECISION_TICK).forGetter(s -> s.spawnAt),
        Codec.INT.optionalFieldOf("late_roll_day",0).forGetter(s -> s.lateRollDay)
    ).apply(i, HorrorNight::new));

    int wave;
    int decidedDay;
    private int visitor, lastVisitor, spawnAt;
    private int lateRollDay;
    static final int RANDOM_FIRST_DAY=11, RANDOM_PERCENT=20;
    static final int FIRST_MIN_DELAY=100, FIRST_MAX_DELAY=200;
    static final int MIN_DELAY=200, MAX_DELAY=1200;
    private final Map<String, Sleep> sleep;
    private final Map<String, Integer> prey;

    HorrorNight() { this(0, Map.of(), Map.of(),0,-1,-1,DECISION_TICK,0); }
    private HorrorNight(int wave, Map<String, Sleep> sleep, Map<String, Integer> prey,int decidedDay,int visitor,int lastVisitor,int spawnAt,int lateRollDay) {
        this.lateRollDay=lateRollDay;
        this.visitor=validVisitor(visitor)?visitor:-1;
        this.lastVisitor=validVisitor(lastVisitor)?lastVisitor:-1;
        // Preserve an already saved Alpha.20 appointment, even when it used a longer delay.
        this.spawnAt=Math.clamp(spawnAt,DECISION_TICK,(int)RaidManager.SUNRISE_TICK-1);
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
        if (wave == day && !randomNight(day)) prey.remove(key);
        return true;
    }
    boolean rolledLate(int day){return Math.abs(lateRollDay)>=day;}
    boolean randomNight(int day){return day>=RANDOM_FIRST_DAY&&lateRollDay==day;}
    boolean rollLate(int day,int roll){
        if(day<RANDOM_FIRST_DAY||day>100)return false;
        if(!rolledLate(day))lateRollDay=roll<RANDOM_PERCENT?day:-day;
        return randomNight(day);
    }
    boolean hasPrey(){return !prey.isEmpty();}
    private static boolean validVisitor(int index){return index>=0&&index<HorrorKind.values().length;}
    static HorrorKind choose(int streak,int previous,int roll){
        int preferred=streak-THRESHOLD;
        if(validVisitor(preferred)&&preferred!=previous)return HorrorKind.values()[preferred];
        int count=HorrorKind.values().length-(validVisitor(previous)?1:0);
        int index=Math.floorMod(roll,count);
        if(validVisitor(previous)&&index>=previous)index++;
        return HorrorKind.values()[index];
    }
    void start(int day, Iterable<UUID> players) {
        prey.clear();
        players.forEach(player -> prey.put(player.toString(), 0));
        int streak=prey.keySet().stream().mapToInt(k->sleep.getOrDefault(k,Sleep.EMPTY).streak()).max().orElse(THRESHOLD);
        var random=java.util.concurrent.ThreadLocalRandom.current();
        boolean forced=randomNight(day);
        visitor=choose(forced?THRESHOLD+HorrorKind.values().length:streak,lastVisitor,random.nextInt(12)).ordinal();
        lastVisitor=visitor;
        spawnAt=DECISION_TICK+(!forced&&streak<=THRESHOLD
            ?random.nextInt(FIRST_MIN_DELAY,FIRST_MAX_DELAY+1)
            :random.nextInt(MIN_DELAY,MAX_DELAY+1));
        wave=day;
    }
    HorrorKind visitor(){return validVisitor(visitor)?HorrorKind.values()[visitor]:HorrorKind.legacyVisitor(wave,1);}
    int spawnAt(){return spawnAt;}
    void scheduleFrom(long decisionTime){
        spawnAt=(int)Math.min(RaidManager.SUNRISE_TICK-1,spawnAt+Math.max(0,decisionTime-DECISION_TICK));
    }
    boolean ready(UUID player,int day,long time){return time>=spawnAt&&needs(player,day,1);}
    boolean complete(UUID player,int day,HorrorKind kind){
        // Old mid-night saves can contain two already spawned mobs; don't invalidate their other encounter.
        return validVisitor(visitor)&&visitor()==kind&&targets(player,day)&&!needs(player,day,1)
            &&prey.remove(player.toString())!=null;
    }
    boolean targets(UUID player, int day) { return wave == day && prey.containsKey(player.toString()); }
    boolean needs(UUID player, int day, int slot) {
        return slot==1 && targets(player,day) && prey.get(player.toString())==0;
    }
    void spawned(UUID player, int slot) { prey.computeIfPresent(player.toString(), (key, mask) -> mask | slot); }
    void end() { wave=0; prey.clear(); visitor=-1; spawnAt=DECISION_TICK; }
}
