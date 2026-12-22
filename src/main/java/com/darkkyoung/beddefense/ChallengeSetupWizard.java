package com.darkkyoung.beddefense;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * Recreates the AllBlocks master settings pattern without sharing code or state.
 * New runs choose the actual ordinary raid frequency; older runs retain their saved roster stride.
 * Settings persist separately from the run lifecycle and are immutable once started.
 */
public final class ChallengeSetupWizard {
    private static final Map<MinecraftServer, Session> SESSIONS = new WeakHashMap<>();
    // A disconnected player may have persisted their temporary Adventure mode.
    // Restore it on their next join after an aborted countdown.
    private static final Map<MinecraftServer, Map<UUID, GameType>> DEFERRED_RESTORE = new WeakHashMap<>();
    private static final int COUNTDOWN_TICKS = 60;
    private ChallengeSetupWizard() { }

    private static final class Session {
        final UUID owner;
        String difficulty = "보통";
        boolean resetTime = false;
        int raidPeriod = 1;
        boolean customPeriod = false;
        boolean resetInventory = true;
        int countdown = -1;
        int lastSecond = -1;
        final Map<UUID, GameType> previousGameModes = new HashMap<>();

        Session(UUID owner) { this.owner = owner; }
    }

    public static boolean begin(MinecraftServer server, ServerPlayer player) {
        if (ChallengeData.get(server.overworld()).running()) {
            player.sendSystemMessage(Component.literal("§e이미 진행 중입니다. 설정을 다시 시작할 수 없습니다."));
            return false;
        }
        Session previous = SESSIONS.get(server);
        if (previous != null && previous.countdown >= 0
                && server.getPlayerList().getPlayer(previous.owner) != null) {
            player.sendSystemMessage(Component.literal("§e게임 시작 카운트다운이 진행 중입니다."));
            return false;
        }
        if (previous != null && !previous.owner.equals(player.getUUID()) &&
                server.getPlayerList().getPlayer(previous.owner) != null) {
            player.sendSystemMessage(Component.literal("§c다른 플레이어가 설정 중입니다."));
            return false;
        }
        // A replacement setup after its owner disconnected must not strand other players in Adventure.
        if (previous != null) restoreGameModes(server,previous);
        Session session = new Session(player.getUUID());
        ChallengeOptionsData saved=ChallengeOptionsData.get(server.overworld());
        session.difficulty=saved.difficulty();session.resetTime=saved.resetWorldClock();session.raidPeriod=saved.raidPeriod();session.customPeriod=saved.customPeriod();session.resetInventory=saved.resetInventory();
        SESSIONS.put(server, session);
        show(player, session);
        return true;
    }

    public static boolean setDifficulty(MinecraftServer server, ServerPlayer player, String difficulty) {
        Session s = controlled(server, player);
        if (s == null || !java.util.List.of("쉬움", "보통", "어려움").contains(difficulty)) return false;
        s.difficulty = difficulty;
        persist(server,s);
        show(player,s);
        return true;
    }
    public static boolean setTime(MinecraftServer server, ServerPlayer player, boolean reset) {
        Session s = controlled(server, player);
        if (s == null) return false;
        s.resetTime = reset;
        persist(server,s);
        show(player,s);
        return true;
    }
    public static boolean setInventory(MinecraftServer server,ServerPlayer player,boolean reset){
        Session s=controlled(server,player);
        if(s==null)return false;
        s.resetInventory=reset;persist(server,s);show(player,s);
        return true;
    }
    public static boolean setInterval(MinecraftServer server, ServerPlayer player, int interval) {
        Session s = controlled(server, player);
        if (s == null || !RaidSchedule.validNew(interval)) return false;
        s.raidPeriod = interval;
        s.customPeriod = !RaidSchedule.preset(interval);
        persist(server,s);
        show(player,s);
        return true;
    }
    public static boolean manual(MinecraftServer server, ServerPlayer player) {
        Session s=controlled(server,player);
        if(s==null)return false;
        s.customPeriod=true;
        persist(server,s);show(player,s);
        return true;
    }
    public static boolean adjustPeriod(MinecraftServer server,ServerPlayer player,int delta){
        Session s=controlled(server,player);
        if(s==null||!s.customPeriod||!RaidSchedule.validDelta(delta))return false;
        s.raidPeriod=RaidSchedule.adjust(s.raidPeriod,delta);
        persist(server,s);show(player,s);
        return true;
    }
    static boolean abort(MinecraftServer server) {
        Session s=SESSIONS.remove(server);
        if(s==null)return false;
        restoreGameModes(server,s);
        server.getPlayerList().broadcastSystemMessage(Component.literal("§e게임 시작을 취소했습니다."),false);
        return true;
    }

    public static boolean cancel(MinecraftServer server, ServerPlayer player) {
        Session s = controlled(server,player);
        if(s==null)return false;
        SESSIONS.remove(server);
        ChallengeMenu.show(player,server);
        return true;
    }
    public static boolean confirm(MinecraftServer server, ServerPlayer player) {
        Session s = controlled(server,player);
        if(s == null)return false;
        if(s.countdown >= 0)return false;
        try {
            prepareCountdownParticipants(server,s);
        } catch (RuntimeException e) {
            restoreGameModes(server,s);
            player.sendSystemMessage(Component.literal("§c게임 시작 준비에 실패했습니다. 아이템은 제거하지 않았습니다."));
            return false;
        }
        s.countdown = COUNTDOWN_TICKS;
        s.lastSecond = 3;
        // AllBlocks master: remove the chat overlay first, then show title 3/2/1.
        ChallengeMenu.closeChatForCountdown(server);
        countdownTitle(server,3);
        return true;
    }
    public static void tick(MinecraftServer server) {
        Session s = SESSIONS.get(server);
        if(s==null||s.countdown<0)return;
        ServerPlayer owner = server.getPlayerList().getPlayer(s.owner);
        if(owner==null){
            restoreGameModes(server,s);
            SESSIONS.remove(server);
            return;
        }
        if (ChallengeData.get(server.overworld()).running()){
            restoreGameModes(server,s);
            SESSIONS.remove(server);
            return;
        }
        // Include eligible players who arrived during the countdown without clearing items early.
        try {
            prepareCountdownParticipants(server,s);
        } catch (RuntimeException e) {
            restoreGameModes(server,s);
            owner.sendSystemMessage(Component.literal("§c게임 시작 준비에 실패했습니다. 아이템은 제거하지 않았습니다."));
            SESSIONS.remove(server);
            return;
        }
        --s.countdown;
        if (s.countdown <= 0) {
            // Settings were saved on each edit; only the run begins after the countdown.
            if(s.resetTime) {
                String[] commands = {
                    "time of minecraft:overworld rate 1",
                    "time of minecraft:overworld resume",
                    "time of minecraft:overworld set 0"
                };
                try {
                    for (String command : commands)
                        server.getCommands().performPrefixedCommand(
                                server.createCommandSourceStack().withSuppressedOutput(), command);
                } catch(Exception e) {
                    restoreGameModes(server,s);
                    owner.sendSystemMessage(Component.literal("§c시간 초기화가 실패해 도전을 시작하지 않았습니다."));
                    SESSIONS.remove(server);
                    return;
                }
            }
            persist(server,s);
            // startNow commits challenge state first, then clears inventory and switches to
            // Survival before displaying the "시작!" title. Failed starts restore prior modes.
            try {
                if(!ChallengeMenu.startNow(owner,server))restoreGameModes(server,s);
            } finally {
                if(!ChallengeData.get(server.overworld()).running())restoreGameModes(server,s);
                SESSIONS.remove(server);
            }
            return;
        }
        int second=(s.countdown + 19)/20;
        if(second>0 && second!=s.lastSecond){
            s.lastSecond=second;
            countdownTitle(server,second);
        }
    }

    private static void prepareCountdownParticipants(MinecraftServer server,Session s) {
        ChallengeData run=ChallengeData.get(server.overworld());
        for(ServerPlayer candidate:server.getPlayerList().getPlayers()) {
            // Keep unrelated spectator observers untouched, but allow the setup owner and
            // eliminated participants from the last completed run to restart in Survival.
            if(!candidate.getUUID().equals(s.owner) && candidate.isSpectator()
                    && !run.wasParticipant(candidate.getUUID()))continue;
            s.previousGameModes.putIfAbsent(candidate.getUUID(),
                    candidate.gameMode.getGameModeForPlayer());
            // Direct server API: no vanilla /gamemode or /clear command feedback in chat.
            if(candidate.gameMode.getGameModeForPlayer()!=GameType.ADVENTURE)
                candidate.setGameMode(GameType.ADVENTURE);
        }
    }

    private static void restoreGameModes(MinecraftServer server,Session s) {
        for(var entry:s.previousGameModes.entrySet()) {
            ServerPlayer candidate=server.getPlayerList().getPlayer(entry.getKey());
            if(candidate==null){
                DEFERRED_RESTORE.computeIfAbsent(server,ignored->new HashMap<>())
                        .put(entry.getKey(),entry.getValue());
            }else if(candidate.gameMode.getGameModeForPlayer()!=entry.getValue()) {
                candidate.setGameMode(entry.getValue());
            }
        }
        s.previousGameModes.clear();
    }
    /** Called on JOIN after lifecycle reconciliation; never touches another observer's inventory. */
    static void restoreAfterJoin(MinecraftServer server,ServerPlayer player){
        Map<UUID,GameType> pending=DEFERRED_RESTORE.get(server);
        if(pending==null)return;
        GameType original=pending.remove(player.getUUID());
        if(pending.isEmpty())DEFERRED_RESTORE.remove(server);
        if(original==null)return;
        ChallengeData run=ChallengeData.get(server.overworld());
        GameType target=run.running() && run.participating(player.getUUID())
                ?GameType.SURVIVAL:original;
        if(player.gameMode.getGameModeForPlayer()!=target)player.setGameMode(target);
    }

    private static void countdownTitle(MinecraftServer server, int second) {
        // Native vanilla commands mimic the existing AllBlocks 3-second countdown.
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(),
                "title @a title {\"text\":\""+second+"\",\"color\":\"gold\",\"bold\":true}");
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(),
                "execute as @a at @s run playsound minecraft:block.note_block.pling master @s ~ ~ ~ 0.65 "+(second==3?0.93:second==2?1.1:1.3));
    }

    private static void persist(MinecraftServer server,Session s) {
        var options=ChallengeOptionsData.get(server.overworld());
        options.updatePeriod(s.difficulty,s.resetTime,s.raidPeriod,s.customPeriod);
        options.setResetInventory(s.resetInventory);
    }
    private static Session controlled(MinecraftServer server, ServerPlayer player) {
        Session s=SESSIONS.get(server);
        if(s==null||s.countdown>=0||!s.owner.equals(player.getUUID())
                ||ChallengeData.get(server.overworld()).running()) {
            player.sendSystemMessage(Component.literal("§c설정 권한이 없거나 이미 시작되었습니다. /beddefense"));
            return null;
        }
        return s;
    }

    private static MutableComponent choice(String label, String command, boolean active) {
        return Component.literal(label).withStyle(style -> style
                .withColor(active?ChatFormatting.GREEN:ChatFormatting.GRAY)
                .withBold(active)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("선택: "+label))));
    }

    /** Dedicated pale-lime primary action, distinct from the gray inactive options. */
    static MutableComponent confirmStartButton() {
        return Component.literal(" [설정 완료 · 시작] ").withStyle(style -> style
                .withColor(TextColor.fromRgb(0xA8FF73))
                .withBold(true)
                .withClickEvent(new ClickEvent.RunCommand("/beddefense setup confirm"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("설정을 확정하고 3초 후 시작합니다"))));
    }

    public static void show(ServerPlayer player, Session s) {
        if(ChallengeMenu.sendScreen(player,new com.darkkyoung.beddefense.network.ChallengeScreenPayload(
            com.darkkyoung.beddefense.network.ChallengeScreenPayload.SETUP,s.difficulty,s.resetTime,s.resetInventory,
            s.raidPeriod,s.customPeriod,0,0,"",false)))return;
        ChallengeMenu.clearMenuChat(player);
        player.sendSystemMessage(Component.literal("§6§l──── 베드 디펜스 · 게임 설정 ────"));
        player.sendSystemMessage(Component.literal("§f난이도: §e"+s.difficulty+" §7(쉬움·보통·어려움 전용 레이드)"));
        player.sendSystemMessage(choice(" [쉬움] ","/beddefense setup difficulty easy",s.difficulty.equals("쉬움"))
                .append(choice("[보통] ","/beddefense setup difficulty normal",s.difficulty.equals("보통")))
                .append(choice("[어려움]","/beddefense setup difficulty hard",s.difficulty.equals("어려움"))));
        player.sendSystemMessage(Component.literal(" "));
        player.sendSystemMessage(Component.literal("§f시작 시 인게임 시간"));
        player.sendSystemMessage(choice(" [현재 시간 유지] ","/beddefense setup time keep",!s.resetTime)
                .append(choice("[1일차 아침으로 초기화]","/beddefense setup time reset",s.resetTime)));
        player.sendSystemMessage(Component.literal(" "));
        player.sendSystemMessage(Component.literal("§f인벤토리 초기화"));
        player.sendSystemMessage(choice(" [ON] ","/beddefense setup inventory on",s.resetInventory)
                .append(choice("[OFF]","/beddefense setup inventory off",!s.resetInventory)));
        player.sendSystemMessage(Component.literal(" "));
        player.sendSystemMessage(Component.literal("§f레이드 주기: §e"+RaidSchedule.label(s.raidPeriod)));
        player.sendSystemMessage(choice(" [1일마다] ","/beddefense setup period 1",!s.customPeriod&&s.raidPeriod==1)
                .append(choice("[3일마다] ","/beddefense setup period 3",!s.customPeriod&&s.raidPeriod==3))
                .append(choice("[5일마다] ","/beddefense setup period 5",!s.customPeriod&&s.raidPeriod==5))
                .append(choice("[10일마다] ","/beddefense setup period 10",!s.customPeriod&&s.raidPeriod==10))
                .append(choice("[수동]","/beddefense setup manual",s.customPeriod)));
        if(s.customPeriod){
            player.sendSystemMessage(choice(" [-10] ","/beddefense setup adjust -10",false)
                    .append(choice("[-5] ","/beddefense setup adjust -5",false))
                    .append(choice("[-1] ","/beddefense setup adjust -1",false))
                    .append(Component.literal("§e§l "+s.raidPeriod+" §r"))
                    .append(choice("[+1] ","/beddefense setup adjust 1",false))
                    .append(choice("[+5] ","/beddefense setup adjust 5",false))
                    .append(choice("[+10]","/beddefense setup adjust 10",false)));
        }
        player.sendSystemMessage(Component.literal(" "));
        player.sendSystemMessage(confirmStartButton()
                .append(choice("[취소]","/beddefense setup cancel",false)));
    }
}
