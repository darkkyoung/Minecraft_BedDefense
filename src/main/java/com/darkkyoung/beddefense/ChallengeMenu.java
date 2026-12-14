package com.darkkyoung.beddefense;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.darkkyoung.beddefense.network.MenuUiPayload;
import com.darkkyoung.beddefense.network.ChallengeScreenPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/** The main entry point is always /beddefense; no separate /bdhud alias. */
public final class ChallengeMenu {
    private ChallengeMenu() { }

    public static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> {
                    if (!handler.player.isRemoved()) {ChallengeLifecycle.join(handler.player,server);ChallengeSetupWizard.restoreAfterJoin(server,handler.player);show(handler.player, server);}
                }));
    }

    /** Mirrors AllBlocks master: remove the last menu before printing its updated state. */
    public static void clearMenuChat(ServerPlayer player) {
        clearMenuChat(player,false);
    }
    private static void clearMenuChat(ServerPlayer player,boolean firstWelcome) {
        if (ServerPlayNetworking.canSend(player, MenuUiPayload.TYPE))
            ServerPlayNetworking.send(player, new MenuUiPayload(false,firstWelcome));
    }

    /** Send once before the first countdown title; avoid leaving chat over the 3-2-1. */
    public static void closeChatForCountdown(MinecraftServer server) {
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(target, MenuUiPayload.TYPE))
                ServerPlayNetworking.send(target, new MenuUiPayload(true));
        }
    }

    public static long overworldClock(MinecraftServer server) {
        return server.clockManager()
                .getInstance(server.overworld().dimensionType().defaultClock().orElseThrow())
                .totalTicks();
    }

    static boolean sendScreen(ServerPlayer player, ChallengeScreenPayload screen) {
        if(!ServerPlayNetworking.canSend(player,ChallengeScreenPayload.TYPE))return false;
        ServerPlayNetworking.send(player,screen);
        return true;
    }

    private static boolean sendCurrentScreen(ServerPlayer player,MinecraftServer server){
        var data=ChallengeData.get(server.overworld());
        var opts=ChallengeOptionsData.get(server.overworld());
        int page=!data.isStarted()?ChallengeScreenPayload.HOME:data.running()?ChallengeScreenPayload.RUNNING:
            data.outcome()==ChallengeData.WON?ChallengeScreenPayload.WON:ChallengeScreenPayload.LOST;
        return sendScreen(player,new ChallengeScreenPayload(page,opts.difficulty(),opts.resetWorldClock(),opts.resetInventory(),
            data.isStarted()?data.raidPeriod():opts.raidPeriod(),opts.customPeriod(),data.day(overworldClock(server)),
            data.elapsedTicks(server.overworld().getGameTime()),data.reason(),data.running()&&data.raidPeriod()==0&&data.participating(player.getUUID())));
    }

    public static void show(ServerPlayer player, MinecraftServer server) {
        if(sendCurrentScreen(player,server))return;
        ChallengeData data = ChallengeData.get(server.overworld());
        // The initial introduction alone expands the chat for all lines.
        // Selecting [게임 시작] sends the regular setup packet and restores vanilla height.
        clearMenuChat(player,!data.isStarted());
        if (!data.isStarted()) {
            // AllBlocks master welcome sequence: greeting, introduction, then action.
            for (Component line : welcomeMessages()) player.sendSystemMessage(line);
            return;
        } else if(!data.running()) {
            player.sendSystemMessage(Component.literal(data.outcome()==ChallengeData.WON?"§a지난 챌린지 성공!":"§c지난 챌린지 실패: "+data.reason()));
            player.sendSystemMessage(button(" [다시 시작] ", ChatFormatting.GREEN,
                    "/beddefense setup","기존 월드를 보존하고 새 도전의 설정을 엽니다"));
            player.sendSystemMessage(Component.literal("§7월드 건축물은 유지됩니다. 인벤토리 초기화는 설정에서 선택하세요."));
        } else {
            player.sendSystemMessage(Component.literal("§a진행 중 §f"
                    + data.day(overworldClock(server)) + "일차"));
            player.sendSystemMessage(button(" [진행 상태] ", ChatFormatting.AQUA,
                    "/beddefense status", "현재 챌린지 상태"));
        }
        player.sendSystemMessage(Component.literal("§7목표: §f100일 안에 엔더 드래곤을 처치하세요."));
        player.sendSystemMessage(Component.literal("§7침대: §f첫 번째 스폰 침대가 유일한 리스폰 지점입니다."));
        player.sendSystemMessage(Component.literal("§7레이드 주기: §f"+(data.raidPeriod()<0?"기존 매일 · 편성 배속 ×"+ChallengeOptionsData.get(server.overworld()).raidStride():RaidSchedule.label(data.raidPeriod()))));
        if(data.running()&&data.raidPeriod()==0&&data.participating(player.getUUID()))
            player.sendSystemMessage(button(" [레이드 시작] ",ChatFormatting.RED,"/beddefense raid","수동 모드에서 오늘 밤 일반 레이드를 시작합니다"));
        if(data.sleeplessHorror())player.sendSystemMessage(Component.translatable("beddefense.horror.rules"));
        player.sendSystemMessage(Component.literal("§7패배: §f침대가 없거나 파괴된 후 죽으면 탈락합니다."));
        player.sendSystemMessage(Component.literal("§7수리: §f에메랄드 1개 = HP 1 · 회수: 침대 파괴"));
        player.sendSystemMessage(Component.literal("§8/beddefense · 채팅 메뉴 다시 열기"));
    }

    /** Build the first-join chat in AllBlocks master's greeting -> overview -> start order. */
    static java.util.List<Component> welcomeMessages() {
        return java.util.List.of(
                Component.literal("§8━━━━━━━━━━━━━━━━━━━━━━━━━━"),
                Component.literal("§6§l[ 베드 디펜스 ]"),
                Component.literal("§f베드 디펜스에 오신 것을 환영합니다!"),
                Component.literal("§f밤이 되면 몬스터들이 당신의 침대를 부수러 옵니다."),
                Component.literal(""),
                Component.literal("§e목표: §f100일 안에 엔더 드래곤을 처치하세요."),
                Component.literal("§7스폰 침대는 당신의 유일한 부활 지점입니다."),
                Component.literal("§7하지만 잠들지 않는 밤이 길어질수록, 어둠 속 무언가가 찾아올지도 모릅니다."),
                Component.literal("§7침대가 파괴되면 하드코어 상태가 됩니다. 부활할 침대 없이 죽으면 탈락합니다."),
                Component.literal(""),
                button("   [게임 시작]", ChatFormatting.GREEN,
                        "/beddefense setup", "난이도·시간·레이드 주기를 설정합니다"),
                Component.literal("§8/beddefense · 채팅 메뉴 다시 열기"),
                Component.literal("§8━━━━━━━━━━━━━━━━━━━━━━━━━━")
        );
    }

    /** Called only after the explicit setup wizard and 3-second countdown. */
    public static boolean startNow(ServerPlayer player, MinecraftServer server) {
        ChallengeData data = ChallengeData.get(server.overworld());
        if (!ChallengeLifecycle.resetFinishedRun(server)) {
            player.sendSystemMessage(Component.literal("§c기존 도전을 정리할 수 없어 다시 시작하지 않았습니다."));
            return false;
        }
        String difficulty = ChallengeOptionsData.get(server.overworld()).difficulty();
        int profile = HardRaidBalance.enabled(difficulty) ? ChallengeData.PROFILE_HARD_264
                : "쉬움".equals(difficulty) ? ChallengeData.PROFILE_EASY_264 : ChallengeData.PROFILE_NORMAL_264;
        if (!data.start(server.overworld().getGameTime(), overworldClock(server), profile, ChallengeOptionsData.get(server.overworld()).raidPeriod())) {
            player.sendSystemMessage(Component.literal("§e이미 진행 중인 챌린지입니다."));
            return false;
        }
        boolean resetInventory=ChallengeOptionsData.get(server.overworld()).resetInventory();
        for(ServerPlayer participant:server.getPlayerList().getPlayers()) {
            if(participant.isSpectator())continue;
            data.join(participant.getUUID());
            // Committed start only: clear main/hotbar/armor/offhand plus carried cursor,
            // then enter Survival. Direct API avoids /clear and /gamemode chat messages.
            if(resetInventory){
                participant.getInventory().clearContent();
                participant.containerMenu.setCarried(ItemStack.EMPTY);
                participant.containerMenu.broadcastChanges();
            }
            participant.setGameMode(GameType.SURVIVAL);
        }
        RaidManager.run(server,"title @a title {\"text\":\"시작!\",\"color\":\"green\"}");
        RaidManager.run(server,"execute as @a at @s run playsound minecraft:entity.player.levelup master @s ~ ~ ~ 1 1");
        server.getPlayerList().broadcastSystemMessage(
                Component.literal("§a§l[베드 디펜스] §f챌린지 시작! §7(1일차 · 00:00:00)"), false);
        server.getPlayerList().broadcastSystemMessage(startHint(), false);
        return true;
    }

    static Component startHint() {
        return Component.literal("밤이 오기 전에 침대를 만드세요!").withStyle(ChatFormatting.GOLD);
    }

    public static void status(ServerPlayer player, MinecraftServer server) {
        if(sendCurrentScreen(player,server))return;
        clearMenuChat(player);
        ChallengeData data = ChallengeData.get(server.overworld());
        if (!data.isStarted()) {
            player.sendSystemMessage(Component.literal("§e도전 시작 전입니다."));
        } else {
            long seconds = data.elapsedTicks(server.overworld().getGameTime()) / 20L;
            String time = String.format(java.util.Locale.ROOT, "%02d:%02d:%02d",
                    seconds / 3600, seconds / 60 % 60, seconds % 60);
            ChallengeOptionsData opts = ChallengeOptionsData.get(server.overworld());
            player.sendSystemMessage(Component.literal((data.running()?"§a진행 중: §f":"§e종료: §f")
                    + data.day(overworldClock(server)) + "일차 · " + time));
            player.sendSystemMessage(Component.literal("§7난이도: " + opts.difficulty()
                    + " · 레이드 주기: " + (data.raidPeriod()<0?"기존 매일 · 편성 배속 ×"+opts.raidStride():RaidSchedule.label(data.raidPeriod()))));
        }
        player.sendSystemMessage(button(" [메뉴] ", ChatFormatting.YELLOW,
                "/beddefense", "메뉴 다시 열기"));
    }

    public static MutableComponent button(String title, ChatFormatting color,
                                           String command, String tooltip) {
        return Component.literal(title)
                .withStyle(style -> style.withColor(color).withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand(command))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(tooltip))));
    }
}
