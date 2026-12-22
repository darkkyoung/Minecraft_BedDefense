package com.darkkyoung.beddefense;

import com.darkkyoung.beddefense.network.HorrorPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
    public static final int IDLE=0, WATCH=1, WALK=2, RUN=3, WINDUP=4, GRIP=5, STRIKE=6, RECOVER=7,
        LEAP=8, HOVER=9, SKITTER=10, SNAP=11;
    private static final EntityDataAccessor<Integer> ANIMATION =
        SynchedEntityData.defineId(SleeplessMob.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> GRIP_DISTANCE =
        SynchedEntityData.defineId(SleeplessMob.class, EntityDataSerializers.FLOAT);
    static final int GRIP_TICKS=25;
    static final double LIFT_HEIGHT=1.55;
    private int motion, motionTicks, motionDelay=25;
    private double hoverHeight;
    private Vec3 gripGoal,gripLast,flightStep=Vec3.ZERO;
    private int observedPhase=-1, observedTick;
    private int strikeTicks;
    private UUID owner;
    private int wave;
    private int cooldown, windup, grip, aftershock, seenTicks;
    private Vec3 anchor;
    private boolean closing;

    SleeplessMob(EntityType<? extends SleeplessMob> type, Level level) {
        super(type, level);
        // The initial dimensions can be cached before LivingEntity attributes are installed.
        refreshDimensions();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){
        super.defineSynchedData(builder);
        builder.define(ANIMATION,IDLE);
        builder.define(GRIP_DISTANCE,2.15f);
    }
    public float gripDistance(){return entityData.get(GRIP_DISTANCE);}
    public int animationPhase(){return entityData.get(ANIMATION);}
    void animationPhase(int phase){if(animationPhase()!=phase)entityData.set(ANIMATION,phase);}
    public float animationAge(float partial){
        int phase=animationPhase();
        if(phase!=observedPhase){observedPhase=phase;observedTick=tickCount;}
        return Math.max(0,tickCount-observedTick+partial);
    }
    void assign(UUID player, int day) {
        owner=player; wave=day; setPersistenceRequired();
        refreshDimensions();
        setHealth(getMaxHealth());
        addEffect(new net.minecraft.world.effect.MobEffectInstance(
            net.minecraft.world.effect.MobEffects.RESISTANCE,-1,0,false,false,false));
    }
    void finishEncounter(ServerLevel level){
        release(level,false);
        if(owner==null)return;
        var state=RaidStateData.get(level.getServer().overworld());
        if(state.horror().complete(owner,wave,kind()))state.setDirty();
    }
    public HorrorKind kind() {
        if (getType() == HorrorRegistry.TALL_ONE) return HorrorKind.WATCHER;
        if (getType() == HorrorRegistry.CRAWLER) return HorrorKind.CRAWLER;
        if (getType() == HorrorRegistry.INTRUDER) return HorrorKind.INTRUDER;
        return HorrorKind.MIMIC;
    }

    // Skip forward only along a clear, loaded corridor. Never cross a wall or enter a shelter.
    private boolean slip(ServerLevel world, ServerPlayer target) {
        Vec3 flat = target.position().subtract(position()).multiply(1, 0, 1);
        if (flat.length() < 9) return false;
        Vec3 delta = flat.normalize().scale(5);
        var swept = getBoundingBox().expandTowards(delta);
        var floor = net.minecraft.core.BlockPos.containing(position().add(delta)).below();
        if (!world.hasChunksAt(net.minecraft.core.BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                net.minecraft.core.BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))
                || !world.getWorldBorder().isWithinBounds(swept)
                || !world.noCollision(this, swept) || world.containsAnyLiquid(swept)
                || !world.getBlockState(floor).isFaceSturdy(world, floor, net.minecraft.core.Direction.UP)) return false;
        getNavigation().stop();
        teleportTo(getX()+delta.x, getY(), getZ()+delta.z);
        return true;
    }

    /** Validate a bounded swept volume; no phasing through walls, unloaded chunks or liquids. */
    private static boolean clearStep(ServerLevel world, net.minecraft.world.entity.Entity entity, Vec3 delta){
        var swept=entity.getBoundingBox().expandTowards(delta);
        return world.hasChunksAt(net.minecraft.core.BlockPos.containing(swept.minX,swept.minY,swept.minZ),
            net.minecraft.core.BlockPos.containing(swept.maxX,swept.maxY,swept.maxZ))
            && world.getWorldBorder().isWithinBounds(swept) && world.noCollision(entity,swept)
            && !world.containsAnyLiquid(swept);
    }
    private void face(ServerPlayer player){
        Vec3 v=player.position().subtract(position());
        float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        setYRot(yaw);setYHeadRot(yaw);setYBodyRot(yaw);
    }
    // Separate server state from animation: the movement is real, not a renderer-only trick.
    boolean beginWatcherMotion(ServerLevel world,ServerPlayer target,int next){
        if(kind()!=HorrorKind.WATCHER||grip>0||windup>0||!hasLineOfSight(target))return false;
        Vec3 flat=target.position().subtract(position()).multiply(1,0,1);
        double distance=flat.length();
        if(distance<3.6)return false;
        Vec3 dir=flat.normalize();
        switch(next){
            case LEAP -> {
                if(!onGround()||distance<4.2||!clearStep(world,this,dir.scale(.75).add(0,.63,0)))return false;
                setNoGravity(true);getNavigation().stop();
                flightStep=dir.scale(Math.clamp((distance-2)/7,.47,.82)).add(0,.62,0);
                setDeltaMovement(Vec3.ZERO);
                motionTicks=18;
            }
            case HOVER -> {
                if(!clearStep(world,this,dir.scale(.28).add(0,.32,0)))return false;
                getNavigation().stop();hoverHeight=getY()+.95+getRandom().nextDouble()*.6;
                setNoGravity(true);setDeltaMovement(Vec3.ZERO);
                motionTicks=24+getRandom().nextInt(19);
            }
            case SNAP -> {
                if(!slip(world,target))return false;
                setDeltaMovement(Vec3.ZERO);
                motionTicks=7;
            }
            case SKITTER -> {
                setNoGravity(false);
                getNavigation().moveTo(target,1.68);
                motionTicks=20+getRandom().nextInt(25);
            }
            default -> {return false;}
        }
        motion=next;animationPhase(next);face(target);
        return true;
    }
    private void endWatcherMotion(){
        if(motion==0)return;
        if(motion==HOVER||motion==LEAP){setNoGravity(false);setDeltaMovement(Vec3.ZERO);flightStep=Vec3.ZERO;}
        if(motion!=0)getNavigation().stop();
        motion=motionTicks=0;
        motionDelay=25+getRandom().nextInt(66);
    }
    private boolean tickWatcherMotion(ServerLevel world,ServerPlayer target){
        if(motion==0)return false;
        double range=distanceToSqr(target);
        if(--motionTicks<=0||!hasLineOfSight(target)||range<11.5){
            endWatcherMotion();return false;
        }
        face(target);getLookControl().setLookAt(target,90,60);
        if(motion==HOVER){
            Vec3 direction=target.position().subtract(position()).multiply(1,0,1).normalize();
            double vy=Math.clamp((hoverHeight-getY())*.18,-.18,.23);
            var step=direction.scale(.33+getRandom().nextDouble()*.045).add(0,vy,0);
            if(!clearStep(world,this,step)){endWatcherMotion();return false;}
            // Explicit movement prevents ground navigation/travel from cancelling the hovering velocity.
            getNavigation().stop();
            move(net.minecraft.world.entity.MoverType.SELF,step);
            setDeltaMovement(Vec3.ZERO);
        }else if(motion==LEAP){
            Vec3 step=flightStep;
            if(!clearStep(world,this,step)){endWatcherMotion();return false;}
            getNavigation().stop();
            move(net.minecraft.world.entity.MoverType.SELF,step);
            flightStep=step.multiply(.97,1,.97).add(0,-.082,0);
            setDeltaMovement(Vec3.ZERO);
        }else if(motion==SKITTER&&tickCount%10==0)getNavigation().moveTo(target,1.68);
        else if(motion==SNAP)getNavigation().stop();
        animationPhase(motion);
        return true;
    }
    private boolean liftPlayer(ServerLevel world,ServerPlayer target){
        if(gripGoal==null||gripLast==null||target.distanceToSqr(gripLast)>1.0)return false;
        // The real player's feet move along a checked arc toward the Watcher's hands.
        double progress=Math.clamp((GRIP_TICKS-grip+1)/13.0,0,1);
        progress=progress*progress*(3-2*progress);
        Vec3 desired=anchor.lerp(gripGoal,progress);
        Vec3 delta=desired.subtract(target.position());
        if(delta.lengthSqr()>.0004){
            if(!clearStep(world,target,delta))return false;
            target.connection.teleport(desired.x,desired.y,desired.z,target.getYRot(),target.getXRot());
        }
        gripLast=target.position();
        target.setDeltaMovement(Vec3.ZERO);target.resetFallDistance();
        entityData.set(GRIP_DISTANCE,(float)target.position().subtract(position()).horizontalDistance());
        face(target);
        return true;
    }

    private void hit(ServerLevel world, ServerPlayer target, HorrorKind kind) {
        boolean landed = target.hurtServer(world, damageSources().mobAttack(this), kind.damage);
        strikeTicks = 8;
        animationPhase(STRIKE);
        if (!landed) return;
        if (kind == HorrorKind.CRAWLER) aftershock = 13;
        if (!locksMovement(target)) HorrorManager.effect(target, switch (kind) {
            case CRAWLER -> HorrorPayload.FALL;
            case INTRUDER -> HorrorPayload.BREACH;
            case MIMIC -> HorrorPayload.ECHO;
            default -> HorrorPayload.HIT;
        }, getId(), 18);
        target.playSound(SoundEvents.WARDEN_ATTACK_IMPACT, .65f, kind == HorrorKind.INTRUDER ? .5f : .9f);
    }
    private boolean isGripping(ServerPlayer player) {
        return grip > 0 && isAlive() && !isRemoved() && owner.equals(player.getUUID()) && level() == player.level()
            && player.isAlive() && !player.isSpectator() && !player.isSleeping();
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
            endWatcherMotion();
            release(level, false);
            discard();
            return;
        }
        var target = level.getServer().getPlayerList().getPlayer(owner);
        if (target == null || target.level() != level || target.isSleeping() || !HorrorManager.eligible(target, challenge)) {
            endWatcherMotion();
            getNavigation().stop();
            windup = aftershock = strikeTicks = 0;
            release(level, false);
            animationPhase(IDLE);
            return;
        }
        HorrorKind kind = kind();
        if (cooldown > 0) cooldown--;
        if(motionDelay>0)motionDelay--;
        if (aftershock > 0 && --aftershock == 0 && distanceToSqr(target) < (kind == HorrorKind.CRAWLER ? 5.0 : 36) && hasLineOfSight(target))
            target.hurtServer(level, damageSources().mobAttack(this), 2);
        if (grip > 0) {
            getLookControl().setLookAt(target, 90, 60);
            animationPhase(GRIP);
            if (!isGripping(target) || distanceToSqr(target) > 24 || !hasLineOfSight(target) || !liftPlayer(level,target)) {
                release(level, false);
                return;
            }
            target.setDeltaMovement(Vec3.ZERO);
            getNavigation().stop();
            if (--grip == 0) {
                float health = target.getHealth();
                target.hurtServer(level, damageSources().mobAttack(this), 8);
                boolean wounded = target.getHealth() < health;
                release(level, wounded||target.isCreative());
                strikeTicks=8;
                animationPhase(STRIKE);
                if (wounded && target.isAlive()) aftershock = 24;
            }
            return;
        }
        if(strikeTicks>0){
            getNavigation().stop();
            getLookControl().setLookAt(target,45,45);
            animationPhase(STRIKE);
            if(--strikeTicks==0)animationPhase(RECOVER);
            return;
        }
        if(kind==HorrorKind.WATCHER&&tickWatcherMotion(level,target))return;
        double range = distanceToSqr(target);
        if (windup > 0) {
            animationPhase(WINDUP);
            getNavigation().stop();
            getLookControl().setLookAt(target, 45, 45);
            if (--windup == 0) {
                if (range <= kind.reachSquared*1.96 && hasLineOfSight(target)) {
                    if (kind == HorrorKind.WATCHER && target.onGround() && !target.isPassenger()
                            && !target.isInWater() && !locksMovement(target)) {
                        anchor = target.position();
                        Vec3 away=anchor.subtract(position()).multiply(1,0,1).normalize();
                        double dist=anchor.subtract(position()).horizontalDistance();
                        // Do not drag the player into a wall; the swept lift aborts safely if blocked.
                        Vec3 horizontal=away.scale(Math.clamp(dist,1.75,2.15));
                        gripGoal=new Vec3(getX()+horizontal.x,anchor.y+LIFT_HEIGHT,getZ()+horizontal.z);
                        gripLast=anchor;entityData.set(GRIP_DISTANCE,(float)dist);
                        face(target);getNavigation().stop();setDeltaMovement(Vec3.ZERO);
                        grip = GRIP_TICKS;
                        animationPhase(GRIP);
                        GRIPS.put(owner, this);
                        target.playSound(SoundEvents.SCULK_CLICKING, .85f, .72f);
                        HorrorManager.effect(target, HorrorPayload.GRIP, getId(), grip + 3);
                    } else hit(level, target, kind);
                }
                cooldown = kind.cooldown;
                if (grip == 0 && strikeTicks == 0) animationPhase(RECOVER);
            }
            return;
        }
        if (tickCount % 4 != 0) return;
        boolean sight = hasLineOfSight(target);
        boolean watched = sight && target.getLookAngle().dot(getEyePosition().subtract(target.getEyePosition()).normalize()) > .88;
        if (sight && range < 196 && tickCount % 16 == 0 && !locksMovement(target))
            HorrorManager.effect(target, HorrorPayload.PURSUIT, getId(), 22);
        if (range<400 && tickCount%80==0 && !locksMovement(target)) {
            playSound(switch(kind){
                case WATCHER -> SoundEvents.WARDEN_HEARTBEAT;
                case CRAWLER -> SoundEvents.SPIDER_AMBIENT;
                case MIMIC -> SoundEvents.ENDERMAN_HURT;
                case INTRUDER -> SoundEvents.SCULK_CLICKING;
            }, .45f, .66f);
        }
        if (kind == HorrorKind.MIMIC && !closing && tickCount % 20 == 0) {
            SoundEvents.WOOD.stepSound().ifPresent(sound -> playSound(sound, .9f, .92f));
            closing = watched || range < 72 || tickCount >= 160;
        }
        if (sight && range <= kind.reachSquared*1.96 && cooldown == 0) {
            windup = kind.windup;
            animationPhase(WINDUP);
            getNavigation().stop();
            getLookControl().setLookAt(target, 90, 60);
            playSound(switch (kind) {
                case WATCHER -> SoundEvents.WARDEN_HEARTBEAT;
                case MIMIC -> SoundEvents.ENDERMAN_HURT;
                case CRAWLER -> SoundEvents.SPIDER_AMBIENT;
                case INTRUDER -> SoundEvents.SCULK_CLICKING;
            }, .75f, .7f);
        } else if(kind==HorrorKind.WATCHER&&sight&&range>16&&motionDelay<=0){
            // A new server-side roll with variable delay, not a canned repeating sequence.
            int roll=getRandom().nextInt(100);
            int next=roll<32?SKITTER:roll<60?LEAP:roll<85?HOVER:!watched?SNAP:SKITTER;
            if(!beginWatcherMotion(level,target,next)){
                motionDelay=12+getRandom().nextInt(28);
                animationPhase(RUN);getNavigation().moveTo(target,1.38);
            }
        } else if (kind == HorrorKind.WATCHER && watched && range > 25 && seenTicks < 16) {
            seenTicks += 4;
            animationPhase(WATCH);
            getNavigation().stop();
            getLookControl().setLookAt(target, 35, 35);
        } else if (tickCount % 12 == 0 || animationPhase() == WATCH) {
            if (kind == HorrorKind.INTRUDER && !watched && sight && tickCount % 72 == 0) slip(level, target);
            boolean rush = switch (kind) {
                case WATCHER -> !watched || seenTicks >= 16 || range < 36;
                case CRAWLER -> range < 81 || tickCount % 60 < 24;
                case INTRUDER -> range < 49;
                case MIMIC -> closing;
            };
            animationPhase(rush ? RUN : WALK);
            getNavigation().moveTo(target, rush ? 1.38 : .94);
        }
    }
    private void release(ServerLevel level, boolean hit) {
        if (owner == null || !GRIPS.remove(owner, this)) return;
        grip = 0;
        anchor = gripGoal = gripLast = null;
        animationPhase(hit?STRIKE:RECOVER);
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(owner);
        if (target == null) return;
        target.resetFallDistance();
        target.setDeltaMovement(Vec3.ZERO);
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
        // Migration from the giant Watcher: visual proportions and collision stay aligned.
        if(kind()==HorrorKind.WATCHER){
            setNoGravity(false); // Never persist a transient hovering state across reload.
            var scale=getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
            if(scale!=null&&(scale.getBaseValue()==2.0||scale.getBaseValue()==1.5)){scale.setBaseValue(HorrorRegistry.giantScale(kind()));refreshDimensions();}
        }
    }
}
