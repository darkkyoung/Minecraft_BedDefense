package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.network.ClockSyncPayload;
import com.darkkyoung.beddefense.network.BedStatusPayload;
import com.darkkyoung.beddefense.network.HudControlPayload;
import com.darkkyoung.beddefense.network.RaidStatusPayload;
import com.darkkyoung.beddefense.network.MenuUiPayload;
import com.darkkyoung.beddefense.network.ChallengeScreenPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.resources.Identifier;

public final class BedDefenseClient implements ClientModInitializer {
    private ChallengeScreenPayload pendingMenu;
    private net.minecraft.client.multiplayer.ClientLevel menuLevel;
    @Override
    public void onInitializeClient() {
        for (var kind : com.darkkyoung.beddefense.HorrorKind.values())
            registerHorrorRenderer(kind.id, context -> new HorrorRenderer(context, kind));
        ClientPlayNetworking.registerGlobalReceiver(com.darkkyoung.beddefense.network.HorrorPayload.TYPE,
            (payload, context) -> context.client().execute(() -> HorrorCues.receive(payload, context.client())));
        // Reuse vanilla beam renderer, but our block entity has no pyramid/effect ticker.
        net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<
                com.darkkyoung.beddefense.RecoveryBeaconBlockEntity,
                net.minecraft.client.renderer.blockentity.state.BeaconRenderState> recoveryRenderer =
                context -> new net.minecraft.client.renderer.blockentity.BeaconRenderer<>();
        net.minecraft.core.Registry.register(
                net.minecraft.client.core.registries.BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                com.darkkyoung.beddefense.RecoveryBeaconRegistry.ENTITY_ID, recoveryRenderer);
        ClientPlayNetworking.registerGlobalReceiver(ClockSyncPayload.TYPE,
                (payload, context) -> context.client().execute(
                        () -> BedDefenseHud.acceptServerTime(
                                payload.overworldDayTime(), payload.challengeElapsedTicks(), payload.challengeDay(), payload.outcome(), payload.raidStart())));
        ClientPlayNetworking.registerGlobalReceiver(BedStatusPayload.TYPE,
                (payload, context) -> context.client().execute(
                        () -> BedDefenseHud.acceptBedState(payload.state(),payload.hp(),payload.maxHp())));
        ClientPlayNetworking.registerGlobalReceiver(HudControlPayload.TYPE,
                (payload, context) -> context.client().execute(() -> {
                    if (payload.action() == 0) BedDefenseHud.toggle();
                    else if (payload.action() == 1) BedDefenseHud.nextPreview();
                    else if (payload.action() == 2) HorrorCues.toggle(context.client());
                }));

        ClientPlayNetworking.registerGlobalReceiver(RaidStatusPayload.TYPE,
                (payload, context) -> context.client().execute(
                    () -> BedDefenseHud.acceptRaidStatus(payload.day(),payload.remaining(),payload.total())));
        ClientPlayNetworking.registerGlobalReceiver(ChallengeScreenPayload.TYPE,
            (payload,context)->context.client().execute(()->{
                pendingMenu=payload;menuLevel=context.client().level;
                WelcomeChatDisplay.show(false);
            }));
        // Same clear/close protocol as AllBlocks master. Serialized packets arrive
        // before subsequent menu/title messages, preventing duplicated menu blocks.
        ClientPlayNetworking.registerGlobalReceiver(MenuUiPayload.TYPE,
                (payload, context) -> context.client().execute(() -> {
                    // Packet reaches the client before the server sends introduction lines.
                    // All non-welcome packets immediately restore the user's native chat height.
                    WelcomeChatDisplay.show(payload.welcome());
                    context.client().gui.hud.getChat().clearMessages(false);
                    if (payload.closeScreen()) {
                        pendingMenu=null;
                        context.client().gui.setScreen(null);
                    }
                }));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("beddefense", "hud"),
                BedDefenseHud::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("beddefense", "horror"), HorrorCues::render);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            HorrorCues.tick(client);
            if (client.level == null || client.player == null) {
                BedDefenseHud.onDisconnected();
                WelcomeChatDisplay.show(false);
                pendingMenu=null;menuLevel=null;
            } else if(pendingMenu!=null) {
                if(menuLevel!=null&&menuLevel!=client.level){pendingMenu=null;menuLevel=null;return;}
                if(client.gui.screen()==null||client.gui.screen() instanceof BedDefenseScreen||client.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen){
                    var next=pendingMenu;pendingMenu=null;
                    client.gui.setScreen(new BedDefenseScreen(next));
                }
            }
        });
    }
    private static void registerHorrorRenderer(String id, net.minecraft.client.renderer.entity.EntityRendererProvider<com.darkkyoung.beddefense.SleeplessMob> renderer) {
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
            Identifier.fromNamespaceAndPath("beddefense", id), renderer);
    }
}
