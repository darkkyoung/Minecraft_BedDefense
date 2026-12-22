package com.darkkyoung.beddefense;

import com.darkkyoung.beddefense.network.HorrorPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public final class HorrorManager {
    static final int THRESHOLD = HorrorNight.THRESHOLD;
    static final int SPAWN_PULSE=20;
    record SearchBand(int minRadius,int maxRadius,int vertical){}
    static SearchBand searchBand(long overdue){
        if(overdue<200)return new SearchBand(15,25,4);
        if(overdue<600)return new SearchBand(12,32,6);
        return new SearchBand(10,40,8);
    }
    private static final int MAX_ATTEMPTS_PER_PULSE = 8;

    private HorrorManager() {}
    public static int raidStart(boolean horror) { return horror ? HorrorNight.DECISION_TICK : (int)RaidManager.BEDTIME_TICK; }

    static boolean eligible(ServerPlayer player, ChallengeData challenge) {
        return player.isAlive() && !player.isSpectator()
            && challenge.participating(player.getUUID());
    }

    private static boolean rollLate(RaidStateData state,int day){
        var night=state.horror();
        if(day>=HorrorNight.RANDOM_FIRST_DAY&&day<=100&&!night.rolledLate(day)){
            night.rollLate(day,java.util.concurrent.ThreadLocalRandom.current().nextInt(100));
            state.setDirty();
        }
        return night.randomNight(day);
    }
    public static boolean blocksSleep(ServerPlayer player){
        if(!(player.level() instanceof ServerLevel world)||!world.dimension().equals(Level.OVERWORLD))return false;
        var server=world.getServer();
        var challenge=ChallengeData.get(world);
        if(!challenge.running()||!challenge.sleeplessHorror()||!eligible(player,challenge))return false;
        long clock=ChallengeMenu.overworldClock(server);
        int day=(int)challenge.day(clock);
        if(day<HorrorNight.RANDOM_FIRST_DAY||day>100||Math.floorMod(clock,24000)>=RaidManager.SUNRISE_TICK)return false;
        var state=RaidStateData.get(world);
        var night=state.horror();
        if(night.decidedDay>=day)return night.randomNight(day)&&night.wave==day&&night.hasPrey();
        return rollLate(state,day);
    }
    static boolean decide(MinecraftServer server, ChallengeData challenge, RaidStateData state, int day) {
        if(state.horror().decidedDay>=day)return state.horror().wave==day;
        if (server.getPlayerList().getPlayers().stream().noneMatch(p -> eligible(p, challenge))) return true;
        List<UUID> prey = new ArrayList<>();
        boolean randomNight=rollLate(state,day);
        long time = Math.floorMod(ChallengeMenu.overworldClock(server), 24000);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!eligible(player, challenge)) continue;
            if (player.isSleeping() && !randomNight) {
                // A player who got into bed just before the cutoff deserves the full sleep interval.
                // This delays the whole nightly decision, but never more than vanilla's 100 ticks.
                if (player.getSleepTimer() >= 100) rested(player);
                else if (time < HorrorNight.DECISION_TICK + 100) return true;
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!eligible(player, challenge)) continue;
            int streak = state.horror().evaluate(player.getUUID(), day);
            if (randomNight || streak >= THRESHOLD) prey.add(player.getUUID());
            else if (streak > 0) player.sendSystemMessage(Component.translatable("beddefense.horror.streak", streak, THRESHOLD), true);
            state.setDirty();
        }
        state.horror().decidedDay=day;
        state.setDirty();
        if (prey.isEmpty()) return false;
        state.launchHorror(day, prey);
        state.horror().scheduleFrom(time);
        state.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (eligible(player, challenge)) {
                player.sendSystemMessage(Component.translatable("beddefense.horror.night"));
                if (prey.contains(player.getUUID())) effect(player, HorrorPayload.OMEN, -1, 65);
            }
        }
        return true;
    }

    static void tick(MinecraftServer server, ChallengeData challenge, RaidStateData state, int day, long time) {
        ServerLevel world = server.overworld();
        HorrorNight horror = state.horror();
        if (horror.wave > 0 && (horror.wave != day || time >= RaidManager.SUNRISE_TICK || time < HorrorNight.DECISION_TICK)) {
            horror.end();
            state.setDirty();
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSleeping() && time>=RaidManager.BEDTIME_TICK && time<RaidManager.SUNRISE_TICK && blocksSleep(player)) {
                player.stopSleepInBed(true,true);
                player.sendSystemMessage(Component.translatable("beddefense.horror.no_sleep"),true);
            } else if (player.isSleeping() && player.getSleepTimer() >= 100) rested(player);
        }
        if (horror.wave != day || world.getGameTime() % SPAWN_PULSE != 0) return;
        // Rotate the first eligible player and cap world/chunk/placement checks on large servers.
        var players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        int start = Math.floorMod(world.getGameTime() / SPAWN_PULSE, players.size());
        int attempts = MAX_ATTEMPTS_PER_PULSE;
        for (int i = 0; i < players.size() && attempts > 0; i++) {
            ServerPlayer player = players.get((start + i) % players.size());
            if (player.level() != world || player.isSleeping() || !eligible(player, challenge)) continue;
            UUID id = player.getUUID();
            if (!horror.ready(id,day,time)) continue;
            attempts -= 4;
            if (spawn(world, player, day, HorrorRegistry.type(horror.visitor()),searchBand(time-horror.spawnAt()))) {
                horror.spawned(id, 1);
                state.setDirty();
            }
        }
    }

    public static void rested(ServerPlayer player) {
        if (!player.isSleeping() || player.getSleepTimer() < 100
                || !(player.level() instanceof ServerLevel world) || !world.dimension().equals(Level.OVERWORLD)) return;
        var server = world.getServer();
        var challenge = ChallengeData.get(world);
        if (!challenge.running() || !challenge.sleeplessHorror() || !eligible(player, challenge)) return;
        long clock = ChallengeMenu.overworldClock(server);
        long time = Math.floorMod(clock, 24000);
        // Vanilla advances the clock to morning before waking sleepers.
        int day = (int)challenge.day(clock) - (time < RaidManager.BEDTIME_TICK ? 1 : 0);
        if (day < 1) return;
        var state = RaidStateData.get(world);
        if (state.horror().rest(player.getUUID(), day)) state.setDirty();
    }

    private static boolean spawn(ServerLevel level, ServerPlayer player, int day, EntityType<SleeplessMob> type, SearchBand band) {
        // Never force-load a chunk or spawn inside the player's shelter.
        double behind = Math.toRadians(player.getYRot() + 180);
        var random = level.getRandom();
        for (int i = 0; i < 4; i++) {
            double angle = behind + (random.nextDouble() - 0.5) * Math.PI * 1.5;
            int radius = band.minRadius()+random.nextInt(band.maxRadius()-band.minRadius()+1);
            int x = (int)Math.floor(player.getX() - Math.sin(angle) * radius);
            int z = (int)Math.floor(player.getZ() + Math.cos(angle) * radius);
            for (int offset=0;offset<=2*band.vertical();offset++) {
                int dy=offset==0?0:(offset%2==1?(offset+1)/2:-offset/2);
                var pos = new BlockPos(x, player.blockPosition().getY() + dy, z);
                if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                    || !level.getFluidState(pos).isEmpty()
                    || !level.getFluidState(pos.above()).isEmpty()) continue;
                SleeplessMob mob = type.create(level, EntitySpawnReason.EVENT);
                if (mob == null) return false;
                mob.setPos(x + .5, pos.getY(), z + .5);
                var bounds=mob.getBoundingBox();
                if (!level.hasChunksAt(BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ),
                    BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ))
                    || !level.getWorldBorder().isWithinBounds(bounds)
                    || !level.noCollision(mob,bounds) || level.containsAnyLiquid(bounds)) continue;
                mob.assign(player.getUUID(), day);
                if (level.addFreshEntity(mob)) {
                    player.playSound(SoundEvents.WARDEN_TENDRIL_CLICKS, .65f, .82f);
                    return true;
                }
            }
        }
        return false;
    }

    static void effect(ServerPlayer player, int phase, int entityId, int ticks) {
        if (ServerPlayNetworking.canSend(player, HorrorPayload.TYPE))
            ServerPlayNetworking.send(player, new HorrorPayload(phase, entityId, ticks));
    }
}
