package com.darkkyoung.beddefense;

import com.darkkyoung.beddefense.network.HorrorPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** No vanilla target selector, raid ledger, bed attacks, block breaking, or compulsory death. */
public final class SleeplessMob extends Monster {
    private static final Map<UUID, SleeplessMob> GRIPS = new HashMap<>();
    private UUID owner;
    private int wave;
    private int cooldown, windup, grip, aftershock, seenTicks;
    private Vec3 anchor;
    private boolean closing;

    SleeplessMob(EntityType<? extends SleeplessMob> type, Level level) { super(type, level); }
    void assign(UUID player, int day) { owner = player; wave = day; setPersistenceRequired(); }
    private boolean mimic() { return getType() == HorrorRegistry.MIMIC; }
    private boolean isGripping(ServerPlayer player) {
        return grip > 0 && isAlive() && !isRemoved() && owner.equals(player.getUUID()) && level() == player.level()
            && player.isAlive() && !player.isSpectator() && !player.isCreative() && !player.isSleeping();
    }
    public static boolean locksMovement(ServerPlayer player) {
        var mob = GRIPS.get(player.getUUID());
        return mob != null && mob.isGripping(player);
    }
    static void releaseTracked(net.minecraft.world.entity.Entity entity, ServerLevel level) {
        if (entity instanceof SleeplessMob mob) mob.release(level, false);
        if (entity instanceof ServerPlayer player) {
            var mob = GRIPS.get(player.getUUID());
            if (mob != null) mob.release(level, false);
        }
    }
    static void resetGrips() { GRIPS.clear(); }

    @Override protected void customServerAiStep(ServerLevel level) {
        var world = level.getServer().overworld();
        var challenge = ChallengeData.get(world);
        var horror = RaidStateData.get(world).horror();
        long clock = ChallengeMenu.overworldClock(level.getServer());
        long time = Math.floorMod(clock, 24000);
        if (owner == null || level != world || !challenge.running() || !challenge.sleeplessHorror()
                || wave != challenge.day(clock) || time < HorrorNight.DECISION_TICK || time >= RaidManager.SUNRISE_TICK
                || !horror.targets(owner, wave)) {
            release(level, false);
            discard();
            return;
        }
        var target = level.getServer().getPlayerList().getPlayer(owner);
        if (target == null || target.level() != level || target.isSleeping() || !HorrorManager.eligible(target, challenge)) {
            getNavigation().stop();
            windup = aftershock = 0;
            release(level, false);
            return;
        }
        if (cooldown > 0) cooldown--;
        if (aftershock > 0 && --aftershock == 0 && distanceToSqr(target) < 36 && hasLineOfSight(target))
            target.hurtServer(level, damageSources().mobAttack(this), 2);
        if (grip > 0) {
            if (!isGripping(target) || distanceToSqr(target) > 10 || target.distanceToSqr(anchor) > 1 || !hasLineOfSight(target)) {
                release(level, false);
                return;
            }
            target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
            getNavigation().stop();
            if (--grip == 0) {
                float health = target.getHealth();
                target.hurtServer(level, damageSources().mobAttack(this), 8);
                boolean wounded = target.getHealth() < health;
                release(level, wounded);
                if (wounded && target.isAlive()) aftershock = 24;
            }
            return;
        }
        double range = distanceToSqr(target);
        if (windup > 0) {
            getNavigation().stop();
            getLookControl().setLookAt(target, 45, 45);
            if (--windup == 0) {
                if (range <= (mimic() ? 4.5 : 6.25) && hasLineOfSight(target)) {
                    if (mimic()) target.hurtServer(level, damageSources().mobAttack(this), 5);
                    else if (target.onGround() && !target.isPassenger() && !target.isInWater() && !locksMovement(target)) {
                        anchor = target.position();
                        grip = 25;
                        GRIPS.put(owner, this);
                        target.playSound(SoundEvents.SCULK_CLICKING, .85f, .72f);
                        HorrorManager.effect(target, HorrorPayload.GRIP, getId(), grip + 3);
                    }
                }
                cooldown = mimic() ? 54 : 145;
            }
            return;
        }
        if (tickCount % 4 != 0) return;
        boolean hasSight = hasLineOfSight(target);
        // The tall one waits in view at a distance. The mimic first announces fake footsteps
        // and then accelerates if the quarry turns to investigate or gets too close.
        boolean watched = hasSight && target.getLookAngle().dot(getEyePosition().subtract(target.getEyePosition()).normalize()) > .88;
        if (mimic() && !closing && tickCount % 20 == 0) {
            SoundEvents.WOOD.stepSound().ifPresent(sound -> playSound(sound, .9f, .92f));
            seenTicks += watched ? 20 : 0;
            closing = seenTicks >= 20 || range < 72 || tickCount >= 220;
        }
        if (hasSight && range <= (mimic() ? 4.5 : 6.25) && cooldown == 0) {
            windup = mimic() ? 11 : 19;
            getNavigation().stop();
            playSound(mimic() ? SoundEvents.ENDERMAN_HURT : SoundEvents.WARDEN_HEARTBEAT, .75f, .8f);
        } else if (!mimic() && watched && range > 25) {
            getNavigation().stop();
            getLookControl().setLookAt(target, 35, 35);
        } else if (tickCount % 12 == 0 && range < 48 * 48) {
            getNavigation().moveTo(target, mimic() && closing ? 1.38 : mimic() ? .78 : 1.13);
        }
    }
    private void release(ServerLevel level, boolean hit) {
        if (owner == null || !GRIPS.remove(owner, this)) return;
        grip = 0;
        anchor = null;
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(owner);
        if (target == null) return;
        HorrorManager.effect(target, hit ? HorrorPayload.HIT : HorrorPayload.CLEAR, getId(), hit ? 32 : 0);
        if (hit) target.playSound(SoundEvents.WARDEN_ATTACK_IMPACT, .65f, .8f);
    }
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (owner != null) out.putString("beddefense_owner", owner.toString());
        out.putInt("beddefense_wave", wave);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        try { owner = UUID.fromString(in.getStringOr("beddefense_owner", "")); }
        catch (IllegalArgumentException ignored) { owner = null; }
        wave = in.getIntOr("beddefense_wave", 0);
    }
}
