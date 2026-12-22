package com.darkkyoung.beddefense;

import com.darkkyoung.beddefense.network.ClockSyncPayload;
import com.darkkyoung.beddefense.network.BedStatusPayload;
import com.darkkyoung.beddefense.network.HudControlPayload;
import com.darkkyoung.beddefense.network.RaidStatusPayload;
import com.darkkyoung.beddefense.network.MenuUiPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Fabric entrypoint: authoritative challenge events, commands and client state synchronization. */
public final class BedDefense implements ModInitializer {
    public static final String MOD_ID = "beddefense";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static int hudClockSyncCounter;

    @Override
    public void onInitialize() {
        // Register the custom one-block recovery beacon before any world loads.
        RecoveryBeaconRegistry.init();
        HorrorRegistry.init();
        PayloadTypeRegistry.clientboundPlay().register(com.darkkyoung.beddefense.network.HorrorPayload.TYPE,
            com.darkkyoung.beddefense.network.HorrorPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ClockSyncPayload.TYPE, ClockSyncPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BedStatusPayload.TYPE, BedStatusPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HudControlPayload.TYPE, HudControlPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RaidStatusPayload.TYPE, RaidStatusPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(MenuUiPayload.TYPE, MenuUiPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(com.darkkyoung.beddefense.network.ChallengeScreenPayload.TYPE,com.darkkyoung.beddefense.network.ChallengeScreenPayload.CODEC);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if(entity.level() instanceof ServerLevel level)
                {RaidManager.onMobDeath(entity,level.getServer());
                if(entity instanceof SleeplessMob mob)mob.finishEncounter(level);
                if(entity instanceof ServerPlayer player)ChallengeLifecycle.death(player);
                if(entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon)ChallengeLifecycle.dragonKilled(level.getServer());}
        });
        ServerLivingEntityEvents.MOB_CONVERSION.register((previous,converted,context)->RaidManager.onConversion(previous,converted));
        ServerEntityEvents.ENTITY_LOAD.register(RaidManager::onLoad);
        ServerEntityEvents.ENTITY_LOAD.register(SpawnBedGlow::onLoad);
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level)->{
            SleeplessMob.releaseTracked(entity,level);
            if(entity.getRemovalReason()!=null&&entity.getRemovalReason().shouldDestroy()){
                RaidManager.onMobDeath(entity,level.getServer());
                // EnderDragon overrides kill without LivingEntity.die; retain an authoritative kill path.
                if(entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                    &&entity.getRemovalReason()==net.minecraft.world.entity.Entity.RemovalReason.KILLED)
                    ChallengeLifecycle.dragonKilled(level.getServer());
            }
            else SiegeController.clear(entity.getUUID());
        });
        ChallengeLifecycle.init();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server->{RaidManager.reset();SleeplessMob.resetGrips();});
        SpawnBedPrototype.init();
        ChallengeMenu.init();

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
                for(String alias:java.util.List.of("무적","invincible")){
                    dispatcher.register(Commands.literal(alias)
                        .requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .executes(ctx -> TestPowers.enable(ctx.getSource().getPlayerOrException()))
                        .then(Commands.literal("off").executes(ctx -> TestPowers.disable(ctx.getSource().getPlayerOrException()))));
                }
                dispatcher.register(Commands.literal("beddefense")
                        .executes(ctx -> {
                            ChallengeMenu.show(ctx.getSource().getPlayerOrException(),ctx.getSource().getServer());
                            return 1;
                        })
                        .then(Commands.literal("start")
                                .executes(ctx -> start(ctx.getSource(), false))
                                .then(Commands.literal("confirm").executes(ctx -> start(ctx.getSource(), true))))
                        .then(Commands.literal("stop").executes(ctx -> stop(ctx.getSource())))
                        .then(Commands.literal("setup")
                                .executes(ctx -> setup(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException()))
                                .then(Commands.literal("difficulty")
                                        .then(Commands.literal("easy").executes(ctx ->
                                                bool(ChallengeSetupWizard.setDifficulty(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),"쉬움"))))
                                        .then(Commands.literal("normal").executes(ctx ->
                                                bool(ChallengeSetupWizard.setDifficulty(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),"보통"))))
                                        .then(Commands.literal("hard").executes(ctx ->
                                                bool(ChallengeSetupWizard.setDifficulty(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),"어려움")))))
                                .then(Commands.literal("time")
                                        .then(Commands.literal("keep").executes(ctx ->
                                                bool(ChallengeSetupWizard.setTime(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),false))))
                                        .then(Commands.literal("reset").executes(ctx ->
                                                bool(ChallengeSetupWizard.setTime(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),true)))))
                                .then(Commands.literal("inventory")
                                        .then(Commands.literal("on").executes(ctx ->
                                                bool(ChallengeSetupWizard.setInventory(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),true))))
                                        .then(Commands.literal("off").executes(ctx ->
                                                bool(ChallengeSetupWizard.setInventory(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),false)))))
                                .then(Commands.literal("period")
                                        .then(Commands.argument("days",IntegerArgument.integer(1,100)).executes(ctx ->
                                                bool(ChallengeSetupWizard.setInterval(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),
                                                        IntegerArgument.getInteger(ctx,"days"))))))
                                .then(Commands.literal("manual").executes(ctx ->
                                        bool(ChallengeSetupWizard.manual(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException()))))
                                .then(Commands.literal("adjust")
                                        .then(Commands.argument("delta",IntegerArgument.integer(-10,10)).executes(ctx ->
                                                bool(ChallengeSetupWizard.adjustPeriod(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException(),
                                                        IntegerArgument.getInteger(ctx,"delta"))))))
                                .then(Commands.literal("confirm").executes(ctx ->
                                        bool(ChallengeSetupWizard.confirm(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException()))))
                                .then(Commands.literal("cancel").executes(ctx ->
                                        bool(ChallengeSetupWizard.cancel(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException())))))
                        .then(Commands.literal("raid").executes(ctx -> bool(RaidManager.launchManual(ctx.getSource().getServer(),ctx.getSource().getPlayerOrException()))))
                        .then(Commands.literal("status").executes(ctx -> {
                            ChallengeMenu.status(ctx.getSource().getPlayerOrException(),ctx.getSource().getServer()); return 1;
                        }))
                        .then(Commands.literal("horrorfx").executes(ctx -> sendHud(ctx.getSource().getPlayerOrException(),2)))
                        .then(Commands.literal("hud").executes(ctx -> sendHud(ctx.getSource().getPlayerOrException(),0)))
                        .then(Commands.literal("debug")
                                .requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
                                .executes(ctx -> {
                                    ctx.getSource().sendSuccess(() -> Component.literal("§6[베드 디펜스] /beddefense debug state · day · raid · hp · cracks · preview"),false);
                                    return 1;
                                })
                                .then(Commands.literal("state").executes(ctx->{
                                    ChallengeMenu.status(ctx.getSource().getPlayerOrException(),ctx.getSource().getServer());
                                    var server=ctx.getSource().getServer();var p=ctx.getSource().getPlayerOrException();
                                    ctx.getSource().sendSuccess(()->Component.literal("bed="+BedVitalData.get(server.overworld()).state(p.getUUID())+" hp="+BedVitalData.get(server.overworld()).hp(p.getUUID())+" player="+ChallengeData.get(server.overworld()).playerState(p.getUUID())+" remaining="+RaidStateData.get(server.overworld()).remaining()
                                        +" horror="+ChallengeData.get(server.overworld()).sleeplessHorror()
                                        +" sleepless="+RaidStateData.get(server.overworld()).horror().streak(p.getUUID())
                                        +" decidedDay="+RaidStateData.get(server.overworld()).horror().decidedDay),false);return 1;
                                }))
                                .then(Commands.literal("day").then(Commands.argument("day",IntegerArgument.integer(1,101)).executes(ctx->{
                                    var server=ctx.getSource().getServer();if(!ChallengeData.get(server.overworld()).running())return 0;
                                    ChallengeData.get(server.overworld()).debugDay(IntegerArgument.getInteger(ctx,"day"),ChallengeMenu.overworldClock(server));return 1;
                                })))
                                .then(Commands.literal("raid").executes(ctx->{var server=ctx.getSource().getServer();var challenge=ChallengeData.get(server.overworld());
                                    if(!challenge.running())return 0;
                                    long clock=ChallengeMenu.overworldClock(server);
                                    int cutoff=HorrorManager.raidStart(challenge.sleeplessHorror());
                                    server.clockManager().setTotalTicks(server.overworld().dimensionType().defaultClock().orElseThrow(),Math.floorDiv(clock,24000)*24000+cutoff);
                                    int day=(int)challenge.day(ChallengeMenu.overworldClock(server));
                                    var state=RaidStateData.get(server.overworld());
                                    if(day<=state.lastRaidDay())return 0;
                                    RaidManager.tick(server); // settle prior night and use the normal scheduler first
                                    if(day==state.lastRaidDay())return 1;
                                    return bool(RaidManager.launch(server,day));}))
                                .then(Commands.literal("hp").then(Commands.argument("hp",IntegerArgument.integer(0,100)).executes(ctx->{
                                    var server=ctx.getSource().getServer();var p=ctx.getSource().getPlayerOrException();int hp=IntegerArgument.getInteger(ctx,"hp");
                                    if(hp==0)SpawnBedPrototype.damage(server,p.getUUID(),100,"debug");else BedVitalData.get(server.overworld()).debugHealth(p.getUUID(),hp);return 1;
                                })))
                                .then(Commands.literal("preview").executes(ctx -> sendHud(ctx.getSource().getPlayerOrException(),1)))
                                .then(Commands.literal("cracks")
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            HitResult hit = player.pick(6.0D, 0.0F, false);
                                            if (hit.getType() != HitResult.Type.BLOCK) {
                                                ctx.getSource().sendFailure(Component.literal("6블록 이내의 조약돌을 바라보세요."));
                                                return 0;
                                            }
                                            BlockPos target = ((BlockHitResult)hit).getBlockPos();
                                            ServerLevel level = (ServerLevel)player.level();
                                            if (!level.getBlockState(target).is(Blocks.COBBLESTONE)) {
                                                ctx.getSource().sendFailure(Component.literal("디버그에서는 조약돌만 파괴할 수 있습니다."));
                                                return 0;
                                            }
                                            if (!BlockCrackDemo.begin(level,target)) return 0;
                                            return 1;
                                        })))
                );
        });

        ServerTickEvents.START_SERVER_TICK.register(server->{ChallengeLifecycle.tick(server);RaidManager.tick(server);});
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BlockCrackDemo.tick(server);
            ChallengeSetupWizard.tick(server);
            SpawnBedPrototype.tick(server);
            RecoveryBeaconManager.tick(server);
            SpawnBedGlow.finishTick(server);
            if (++hudClockSyncCounter < 4) {
                return;
            }
            hudClockSyncCounter = 0;
            long overworldTime = ChallengeMenu.overworldClock(server);
            ChallengeData challenge = ChallengeData.get(server.overworld());
            long elapsed = challenge.elapsedTicks(server.overworld().getGameTime());
            long day = challenge.day(overworldTime);
            ClockSyncPayload payload = new ClockSyncPayload(overworldTime, elapsed, day, challenge.outcome(), HorrorManager.raidStart(challenge.sleeplessHorror()));
            RaidStateData raid=RaidStateData.get(server.overworld());
            RaidStatusPayload raidPayload=new RaidStatusPayload(
                raid.remaining()>0?Math.max(1,(int)raid.activeDay()):0,
                raid.remaining(),
                raid.totalSpawned());
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (ServerPlayNetworking.canSend(player, ClockSyncPayload.TYPE)) {
                    ServerPlayNetworking.send(player, payload);
                    if (ServerPlayNetworking.canSend(player, BedStatusPayload.TYPE)) {
                        ServerPlayNetworking.send(player,
                            new BedStatusPayload(SpawnBedPrototype.status(player,server.overworld())[0],
                                    BedVitalData.get(server.overworld()).hp(player.getUUID()),
                                    BedVitalData.MAX_HEALTH));
                        if(ServerPlayNetworking.canSend(player,RaidStatusPayload.TYPE))
                            ServerPlayNetworking.send(player,raidPayload);
                    }
                }
            }
        });
        LOGGER.info("Bed Defense R1: persistent challenge, unique beds and daily raids initialized.");
    }
    private static boolean canStop(net.minecraft.commands.CommandSourceStack source){
        var p=source.getPlayer();
        return Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)
            || (p!=null&&source.getServer().isSingleplayerOwner(p.nameAndId()));
    }
    private static int stop(net.minecraft.commands.CommandSourceStack source){
        if(!canStop(source)){source.sendFailure(Component.literal("월드 호스트 또는 관리자만 중단할 수 있습니다."));return 0;}
        return bool(ChallengeLifecycle.stop(source.getServer())||ChallengeSetupWizard.abort(source.getServer()));
    }
    private static int start(net.minecraft.commands.CommandSourceStack source,boolean confirm) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var server=source.getServer();var player=source.getPlayerOrException();
        if(ChallengeData.get(server.overworld()).running()){
            if(!canStop(source)){source.sendFailure(Component.literal("현재 게임 중입니다. 재시작은 월드 호스트 또는 관리자만 가능합니다."));return 0;}
            if(!confirm){
                player.sendSystemMessage(Component.literal("§e진행 중인 도전을 초기화하고 다시 시작할까요? 건축물과 일반 아이템은 유지됩니다."));
                player.sendSystemMessage(ChallengeMenu.button(" [재시작 확인] ",net.minecraft.ChatFormatting.RED,"/beddefense start confirm","현재 도전 종료 후 새 게임 설정 열기"));
                return 1;
            }
            if(!ChallengeLifecycle.stop(server))return 0;
        }
        return setup(server,player);
    }
    private static int setup(net.minecraft.server.MinecraftServer server,ServerPlayer player) {
        return bool(ChallengeSetupWizard.begin(server,player));
    }
    private static int bool(boolean yes) { return yes ? 1 : 0; }
    private static int sendHud(ServerPlayer player,int command) {
        if (ServerPlayNetworking.canSend(player,HudControlPayload.TYPE)) {
            ServerPlayNetworking.send(player,new HudControlPayload(command));
            return 1;
        }
        player.sendSystemMessage(Component.literal("§cBed Defense HUD용 클라이언트 연결이 없습니다."));
        return 0;
    }
}
