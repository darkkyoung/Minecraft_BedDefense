package com.darkkyoung.beddefense;

import com.darkkyoung.beddefense.client.BedDefenseHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Actual client rendering/networking smoke; screenshots supplement, not replace, human acceptance. */
public class ClientHudGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context){
        try(var world=context.worldBuilder().create()){
            world.getConnection().waitForChunksRender();
            context.runOnClient(mc->mc.options.guiScale().set(2));
            world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL));
            world.getServer().runOnServer(server ->
                    ChallengeMenu.show(server.getPlayerList().getPlayers().getFirst(),server));
            context.waitFor(mc->mc.gui.screen() instanceof com.darkkyoung.beddefense.client.BedDefenseScreen screen
                &&screen.page()==com.darkkyoung.beddefense.network.ChallengeScreenPayload.HOME);
            context.runOnClient(mc->{
                if(com.darkkyoung.beddefense.client.WelcomeChatDisplay.showing())
                    throw new AssertionError("New graphical menu must not expand legacy chat");
                if(mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("beddefense","textures/gui/night_guardian.png")).isEmpty())
                    throw new AssertionError("Cinematic menu artwork missing");
            });
            context.takeScreenshot("alpha24-cinematic-home");
            context.runOnClient(mc->mc.player.connection.sendCommand("beddefense setup"));
            context.waitFor(mc->mc.gui.screen() instanceof com.darkkyoung.beddefense.client.BedDefenseScreen screen
                &&screen.page()==com.darkkyoung.beddefense.network.ChallengeScreenPayload.SETUP);
            context.waitTicks(3);
            context.runOnClient(mc->mc.player.connection.sendCommand("beddefense setup time reset"));
            context.runOnClient(mc->mc.player.connection.sendCommand("beddefense setup period 3"));
            context.runOnClient(mc->mc.player.connection.sendCommand("beddefense setup inventory off"));
            context.waitTicks(3);
            world.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();
                if(ChallengeOptionsData.get(server.overworld()).resetInventory())throw new AssertionError("Inventory OFF command not saved");
                player.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE,17));
                player.setItemInHand(InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
            });
            context.waitFor(mc->mc.gui.screen() instanceof com.darkkyoung.beddefense.client.BedDefenseScreen screen
                &&!screen.snapshot().resetInventory()&&screen.snapshot().period()==3&&screen.snapshot().resetTime());
            context.takeScreenshot("alpha24-cinematic-settings");
            // Confirm while actual graphical setup is open; countdown must close it.
            context.runOnClient(mc->mc.player.connection.sendCommand("beddefense setup confirm"));
            context.waitFor(mc->mc.gui.screen()==null);
            context.waitTicks(65);context.waitFor(mc->BedDefenseHud.hardcoreRisk());
            world.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();
                if(player.getInventory().countItem(net.minecraft.world.item.Items.STONE)!=17
                    || !player.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD))
                    throw new AssertionError("Inventory OFF did not preserve items");
            });
            context.runOnClient(mc->{if("살아남으세요".equals(title(mc)))
                throw new AssertionError("No bed at challenge start must NOT display raid destruction title");});
            context.runOnClient(mc->{
                if(!"평원".equals(net.minecraft.network.chat.Component.translatable("beddefense.biome.minecraft.plains").getString()))
                    throw new AssertionError("Korean biome fallback is missing in the default English client");
                for (String key:new String[]{"beddefense.horror.rules","beddefense.horror.night","beddefense.horror.streak","beddefense.horror.fx.full","beddefense.horror.fx.reduced","beddefense.horror.fx.off","entity.beddefense.threshold_stalker","entity.beddefense.crawler","entity.beddefense.footstep_mimic","entity.beddefense.intruder","block.beddefense.recovery_beacon"}) {
                    String label=net.minecraft.network.chat.Component.translatable(key,1,3).getString();
                    if(label.chars().noneMatch(cp->cp>=0xAC00&&cp<=0xD7A3))throw new AssertionError("Korean fallback missing: "+key+" "+label);
                }
            });
            context.takeScreenshot("r1-unregistered-hardcore");
            context.runOnClient(mc->mc.player.connection.sendCommand("beddefense"));
            context.waitFor(mc->mc.gui.screen() instanceof com.darkkyoung.beddefense.client.BedDefenseScreen screen
                &&screen.page()==com.darkkyoung.beddefense.network.ChallengeScreenPayload.RUNNING);
            context.takeScreenshot("alpha24-cinematic-running");
            context.runOnClient(mc->mc.gui.screen().onClose());
            context.runOnClient(mc->mc.gui.hud.clearTitles());
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();var level=server.overworld();BlockPos foot=p.blockPosition().offset(2,0,0);
                level.setBlock(foot.below(),Blocks.STONE.defaultBlockState(),3);level.setBlock(foot.south().below(),Blocks.STONE.defaultBlockState(),3);
                var state=BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:white_bed")).defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
                level.setBlock(foot,state.setValue(BedBlock.PART,BedPart.FOOT),2);level.setBlock(foot.south(),state.setValue(BedBlock.PART,BedPart.HEAD),2);
                SpawnBedPrototype.onUse(p,level,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(foot),Direction.UP,foot,false));
            });
            context.waitFor(mc->!BedDefenseHud.hardcoreRisk());
            world.getServer().runCommand("bossbar add beddefense:test {\"text\":\"보스 게이지 겹침 검사\"}");
            world.getServer().runCommand("bossbar set beddefense:test players @a");
            context.waitTicks(20);context.takeScreenshot("r1-placed-normal-hearts");
            world.getServer().runCommand("bossbar remove beddefense:test");
            world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();SpawnBedPrototype.damage(server,p.getUUID(),37,"client_test");});
            context.waitTicks(12);context.takeScreenshot("r1-damaged-hp");
            world.getServer().runOnServer(server->SpawnBedPrototype.pickup(server.getPlayerList().getPlayers().getFirst(),server.overworld()));
            context.waitFor(mc->BedDefenseHud.hardcoreRisk());
            context.runOnClient(mc->{if("살아남으세요".equals(title(mc)))
                throw new AssertionError("Manual bed pickup must NOT display raid destruction title");});
            context.waitTicks(6);context.takeScreenshot("r1-carried-yellow");
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();var health=BedVitalData.get(server.overworld());health.destroy(p.getUUID(),"client_test");
            });
            context.waitTicks(20);
            world.getServer().runOnServer(server->{
                var level=server.overworld();
                var p=server.getPlayerList().getPlayers().getFirst();
                BlockPos oldBed=SpawnBedData.get(level).getPosition(p.getUUID());
                if(oldBed==null || !RecoveryBeaconRegistry.isRecoveryBlock(level,oldBed))
                    throw new AssertionError("Recovery beacon should occupy the original bed foot");
                if(!(level.getBlockEntity(oldBed) instanceof RecoveryBeaconBlockEntity beam)
                        ||beam.getBeamSections().isEmpty())
                    throw new AssertionError("Recovery beacon must provide a visible beam without a pyramid");
            });
            context.takeScreenshot("r1-recovery-beacon-single-block-beam");
            context.takeScreenshot("r1-destroyed-red");
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                BlockPos foot=SpawnBedData.get(server.overworld()).getPosition(p.getUUID());
                if(!RecoveryBeaconManager.open(p,server.overworld(),foot))
                    throw new AssertionError("Owner must be able to open the recovery 3x3 UI");
            });
            context.waitFor(mc->mc.gui.screen() instanceof
                    net.minecraft.client.gui.screens.inventory.DispenserScreen);
            context.takeScreenshot("r1-recovery-3x3-ghost-recipe");
            context.runOnClient(mc->mc.player.closeContainer());
            context.waitTicks(4);
            world.getServer().runOnServer(ChallengeLifecycle::dragonKilled);
            context.waitFor(mc->!BedDefenseHud.hardcoreRisk());context.waitTicks(5);context.takeScreenshot("r1-victory-frozen-timer");
            context.runOnClient(mc->mc.player.connection.sendCommand("beddefense"));
            context.waitFor(mc->mc.gui.screen() instanceof com.darkkyoung.beddefense.client.BedDefenseScreen screen
                &&screen.page()==com.darkkyoung.beddefense.network.ChallengeScreenPayload.WON);
            context.takeScreenshot("alpha24-cinematic-result");
            context.runOnClient(mc->mc.gui.screen().onClose());
            // Separate new run: only a direct raid HP-zero hit is allowed to play the title.
            context.runOnClient(mc->mc.gui.hud.clearTitles());
            world.getServer().runOnServer(server->{
                var level=server.overworld();
                if(!ChallengeLifecycle.resetFinishedRun(server))
                    throw new AssertionError("Finished run must be restartable");
                var p=server.getPlayerList().getPlayers().getFirst();
                ChallengeData state=ChallengeData.get(level);
                if(!state.start(level.getGameTime(),ChallengeMenu.overworldClock(server)))
                    throw new AssertionError("Second run did not start");
                state.join(p.getUUID());
                BlockPos foot=p.blockPosition().offset(3,0,0);
                level.setBlock(foot.below(),Blocks.STONE.defaultBlockState(),3);
                level.setBlock(foot.south().below(),Blocks.STONE.defaultBlockState(),3);
                var bed=BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:white_bed"))
                        .defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
                level.setBlock(foot,bed.setValue(BedBlock.PART,BedPart.FOOT),2);
                level.setBlock(foot.south(),bed.setValue(BedBlock.PART,BedPart.HEAD),2);
                SpawnBedPrototype.onUse(p,level,InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(foot),Direction.UP,foot,false));
                SpawnBedPrototype.damage(server,p.getUUID(),100,"raid");
            });
            context.waitFor(mc->"살아남으세요".equals(title(mc)));
            context.takeScreenshot("r2-only-raid-broke-bed-warning");

            // Actual client registry + entity rendering + short self-expiring FX packet.
            // The separate server GameTest covers movement and damage authority.
            context.runOnClient(mc->mc.gui.hud.clearTitles());
            context.runOnClient(mc->mc.gui.hud.getChat().clearMessages(false));
            int[] shotEntity = new int[1];
            world.getServer().runOnServer(server->{
                var level=server.overworld();
                var player=server.getPlayerList().getPlayers().getFirst();
                var mob=HorrorRegistry.TALL_ONE.create(level,net.minecraft.world.entity.EntitySpawnReason.EVENT);
                if (mob == null) throw new AssertionError("Horror entity not registered");
                var facing=player.getDirection();
                mob.setPos(player.getX()+facing.getStepX()*7.5,player.getY(),player.getZ()+facing.getStepZ()*7.5);
                float yaw=facing.toYRot()+180;
                mob.setYRot(yaw);
                mob.setYHeadRot(yaw);
                mob.setYBodyRot(yaw);
                mob.setNoAi(true);
                mob.setNoGravity(true);
                if (!level.addFreshEntity(mob)) throw new AssertionError("Could not add client renderer fixture");
                shotEntity[0]=mob.getId();
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,mob.position().add(0,2.35,0));
            });
            context.waitFor(mc->mc.level.getEntity(shotEntity[0]) instanceof SleeplessMob);
            context.waitTicks(6);
            context.takeScreenshot("alpha28-watcher-idle-fullbody");
            for(int phase:new int[]{SleeplessMob.WATCH,SleeplessMob.WALK,SleeplessMob.RUN,SleeplessMob.SKITTER,SleeplessMob.LEAP,SleeplessMob.HOVER,SleeplessMob.SNAP,SleeplessMob.STRIKE,SleeplessMob.RECOVER}){
                world.getServer().runOnServer(server->((SleeplessMob)server.overworld().getEntity(shotEntity[0])).animationPhase(phase));
                context.waitFor(mc->((SleeplessMob)mc.level.getEntity(shotEntity[0])).animationPhase()==phase);
                context.waitTicks(phase==SleeplessMob.STRIKE?2:7);
                context.takeScreenshot("alpha28-watcher-phase-"+phase);
            }
            world.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();var mob=(SleeplessMob)server.overworld().getEntity(shotEntity[0]);
                var flat=mob.position().subtract(player.position()).multiply(1,0,1).normalize().scale(2.35);
                mob.setPos(player.getX()+flat.x,player.getY(),player.getZ()+flat.z);
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,mob,
                    net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES);
            });
            world.getServer().runOnServer(server->((SleeplessMob)server.overworld().getEntity(shotEntity[0])).animationPhase(SleeplessMob.WINDUP));
            context.waitFor(mc->((SleeplessMob)mc.level.getEntity(shotEntity[0])).animationPhase()==SleeplessMob.WINDUP);
            context.waitTicks(12);
            context.takeScreenshot("alpha28-watcher-windup");
            world.getServer().runOnServer(server->((SleeplessMob)server.overworld().getEntity(shotEntity[0])).animationPhase(SleeplessMob.GRIP));
            context.waitFor(mc->((SleeplessMob)mc.level.getEntity(shotEntity[0])).animationPhase()==SleeplessMob.GRIP);
            context.waitTicks(5);
            context.takeScreenshot("alpha28-watcher-grip");
            world.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();
                player.connection.teleport(player.getX(),player.getY()+SleeplessMob.LIFT_HEIGHT,player.getZ(),player.getYRot(),player.getXRot());
                player.setNoGravity(true); // renderer fixture only; real grip tested separately
                HorrorManager.effect(player,com.darkkyoung.beddefense.network.HorrorPayload.GRIP,shotEntity[0],60);
            });
            context.waitFor(mc->com.darkkyoung.beddefense.client.HorrorCues.movementLocked());
            context.waitTicks(18);
            context.runOnClient(mc->{
                if (!mc.gameRenderer.getAppliedPostEffects().contains(com.darkkyoung.beddefense.client.HorrorCues.MONO))
                    throw new AssertionError("Grip post effect not applied");
            });
            context.takeScreenshot("alpha28-watcher-grip-closeup");
            world.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();
                player.setNoGravity(false);
                player.connection.teleport(player.getX(),player.getY()-SleeplessMob.LIFT_HEIGHT,player.getZ(),player.getYRot(),player.getXRot());
                HorrorManager.effect(player,com.darkkyoung.beddefense.network.HorrorPayload.CLEAR,shotEntity[0],0);
            });
            context.waitFor(mc->!com.darkkyoung.beddefense.client.HorrorCues.movementLocked());
            context.waitTicks(4);
            context.runOnClient(mc->{
                if (mc.gameRenderer.getAppliedPostEffects().contains(com.darkkyoung.beddefense.client.HorrorCues.MONO))
                    throw new AssertionError("Grip effect outlived its release packet");
            });
            // Observe the new silhouette at actual nighttime, after the view is restored.
            world.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();var mob=(SleeplessMob)server.overworld().getEntity(shotEntity[0]);
                var flat=mob.position().subtract(player.position()).multiply(1,0,1).normalize().scale(7.5);
                mob.setPos(player.getX()+flat.x,player.getY(),player.getZ()+flat.z);
                mob.animationPhase(SleeplessMob.WATCH);
                RaidManager.run(server,"time of minecraft:overworld set 18000");
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,mob.position().add(0,2.35,0));
            });
            context.waitTicks(15);
            context.takeScreenshot("alpha28-watcher-night");
            world.getServer().runOnServer(server->RaidManager.run(server,"time of minecraft:overworld set 1000"));
            context.waitTicks(5);
            for (HorrorKind kind : new HorrorKind[]{HorrorKind.CRAWLER,HorrorKind.MIMIC,HorrorKind.INTRUDER}) {
                world.getServer().runOnServer(server->{
                    var level=server.overworld();
                    var player=server.getPlayerList().getPlayers().getFirst();
                    var previous=level.getEntity(shotEntity[0]);
                    var mob=HorrorRegistry.type(kind).create(level,net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    if (mob==null || previous==null) throw new AssertionError("Missing horror fixture");
                    mob.setPos(previous.position());
                    float yaw=previous.getYRot();
                    previous.discard();
                    mob.setYRot(yaw);
                    mob.setYHeadRot(yaw);
                    mob.setYBodyRot(yaw);
                    mob.setNoGravity(true);
                    mob.setNoAi(true);
                    mob.animationPhase(SleeplessMob.RUN);
                    if (!level.addFreshEntity(mob)) throw new AssertionError("Missing "+kind);
                    shotEntity[0]=mob.getId();
                    player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,mob,
                        net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES);
                });
                context.waitFor(mc->mc.level.getEntity(shotEntity[0]) instanceof SleeplessMob mob
                    && mob.kind()==kind && mob.animationPhase()==SleeplessMob.RUN);
                context.waitTicks(6);
                context.takeScreenshot("alpha19-"+kind.id+"-run");
            }
        }
    }
    private static String title(net.minecraft.client.Minecraft mc){
        try{
            var field=net.minecraft.client.gui.Hud.class.getDeclaredField("title");field.setAccessible(true);
            var value=(net.minecraft.network.chat.Component)field.get(mc.gui.hud);
            return value==null?"":value.getString();
        }catch(ReflectiveOperationException e){throw new AssertionError("Cannot inspect the received title",e);}
    }
}
