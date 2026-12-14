package com.darkkyoung.beddefense;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Persistent setup values, separate from the already-shipped challenge save codec. */
public final class ChallengeOptionsData extends SavedData {
    private static final Codec<ChallengeOptionsData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("difficulty").forGetter(x -> x.difficulty),
            Codec.BOOL.fieldOf("reset_world_clock").forGetter(x -> x.resetWorldClock),
            Codec.INT.fieldOf("raid_stride").forGetter(x -> x.raidStride),
            Codec.INT.optionalFieldOf("raid_period",1).forGetter(x -> x.raidPeriod),
            Codec.BOOL.optionalFieldOf("raid_custom_period",false).forGetter(x -> x.customPeriod),
            Codec.BOOL.optionalFieldOf("reset_inventory",true).forGetter(x -> x.resetInventory)
    ).apply(i, ChallengeOptionsData::new));
    static final SavedDataType<ChallengeOptionsData> TYPE =
            new SavedDataType<>(Identifier.fromNamespaceAndPath("beddefense","challenge_options"),
                    ChallengeOptionsData::new, CODEC, null);

    private String difficulty;
    private boolean resetWorldClock;
    private int raidStride;
    private int raidPeriod;
    private boolean customPeriod;
    private boolean resetInventory;

    private ChallengeOptionsData() {
        this("보통", false, 1, 1, false, true);
    }
    private ChallengeOptionsData(String difficulty, boolean resetWorldClock, int raidStride, int raidPeriod, boolean customPeriod, boolean resetInventory) {
        this.resetInventory=resetInventory;
        this.raidPeriod = RaidSchedule.validNew(raidPeriod) ? raidPeriod : 1;
        this.customPeriod = customPeriod || raidPeriod==0 || !RaidSchedule.preset(this.raidPeriod);
        this.difficulty = difficulty;
        this.resetWorldClock = resetWorldClock;
        this.raidStride = Math.max(1, Math.min(100, raidStride));
    }
    public static ChallengeOptionsData get(ServerLevel world) {
        return world.getDataStorage().computeIfAbsent(TYPE);
    }
    public void update(String difficulty, boolean resetWorldClock, int raidStride) {
        this.difficulty = difficulty;
        this.resetWorldClock = resetWorldClock;
        this.raidStride = Math.max(1, Math.min(100, raidStride));
        setDirty();
    }
    public void updatePeriod(String difficulty, boolean resetWorldClock, int raidPeriod, boolean customPeriod) {
        if (!RaidSchedule.validNew(raidPeriod)) throw new IllegalArgumentException("Invalid raid period");
        this.difficulty = difficulty;
        this.resetWorldClock = resetWorldClock;
        this.raidPeriod = raidPeriod;
        this.customPeriod = customPeriod || !RaidSchedule.preset(raidPeriod);
        setDirty();
    }
    public boolean resetInventory(){return resetInventory;}
    public void setResetInventory(boolean reset){resetInventory=reset;setDirty();}
    public boolean customPeriod() { return customPeriod; }
    public int raidPeriod() { return raidPeriod; }
    public String difficulty() { return difficulty; }
    public boolean resetWorldClock() { return resetWorldClock; }
    public int raidStride() { return raidStride; }
}
