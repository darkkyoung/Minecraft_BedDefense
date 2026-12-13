package com.darkkyoung.beddefense;

/** Old registry IDs remain valid for entities in existing saves. */
public enum HorrorKind {
    WATCHER("threshold_stalker", 19, 145, 6.25, 8),
    CRAWLER("crawler", 9, 62, 4.5, 4),
    MIMIC("footstep_mimic", 11, 54, 4.5, 5),
    INTRUDER("intruder", 14, 85, 5.25, 6);

    public final String id;
    public final int windup, cooldown, damage;
    public final double reachSquared;

    HorrorKind(String id, int windup, int cooldown, double reachSquared, int damage) {
        this.id = id;
        this.windup = windup;
        this.cooldown = cooldown;
        this.reachSquared = reachSquared;
        this.damage = damage;
    }

    static HorrorKind legacyVisitor(int day, int slot) {
        int night = Math.floorMod(day - HorrorNight.THRESHOLD, 4);
        return switch (night) {
            case 0 -> slot == 1 ? WATCHER : CRAWLER;
            case 1 -> slot == 1 ? MIMIC : INTRUDER;
            case 2 -> slot == 1 ? INTRUDER : WATCHER;
            default -> slot == 1 ? CRAWLER : MIMIC;
        };
    }
}
