package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.network.HorrorPayload;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import com.darkkyoung.beddefense.SleeplessMob;
import net.minecraft.network.chat.Component;

public final class HorrorCues {
    private enum Mode { FULL, REDUCED, OFF }
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("beddefense-horror-fx.txt");
    private static Mode mode = load();
    private static int effect, entityId, ticks, initial;
    private static net.minecraft.client.multiplayer.ClientLevel level;
    public static final Identifier MONO = Identifier.fromNamespaceAndPath("beddefense","sleepless");
    private static int pursuit, pursuitEntity=-1;
    private static float pressure;
    private HorrorCues() {}
    private static Mode load() {
        try { return Mode.valueOf(Files.readString(CONFIG).strip()); }
        catch (java.io.IOException | IllegalArgumentException ignored) { return Mode.FULL; }
    }
    static void toggle(Minecraft client) {
        mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
        try { Files.createDirectories(CONFIG.getParent()); Files.writeString(CONFIG, mode.name()); }
        catch (java.io.IOException ignored) {}
        client.gui.hud.setOverlayMessage(Component.translatable("beddefense.horror.fx." + mode.name().toLowerCase(java.util.Locale.ROOT)), false);
    }
    static void receive(HorrorPayload payload, Minecraft client) {
        if (client.player == null || client.level == null) return;
        if (payload.phase() == HorrorPayload.PURSUIT) {
            pursuit = 22;
            pursuitEntity=payload.entityId();
            level = client.level;
            return;
        }
        if (movementLocked() && entityId != payload.entityId() && payload.phase()!=HorrorPayload.GRIP) return;
        if (payload.phase()==HorrorPayload.CLEAR && entityId!=payload.entityId()) return;
        effect = payload.phase();
        entityId = payload.entityId();
        initial = ticks = Math.clamp(payload.ticks(), 0, 80);
        level = client.level;
    }

    public static boolean movementLocked() { return effect == HorrorPayload.GRIP && ticks > 0; }

    static void tick(Minecraft client) {
        if (client.player == null || !client.player.isAlive() || level != client.level || client.level == null) {
            effect = pursuit = ticks = 0;
            pressure = 0;
            level = null;
            return;
        }
        if (pursuit > 0) pursuit--;
        float desired=0;
        if(pursuit>0 && client.level.getEntity(pursuitEntity) instanceof SleeplessMob mob && mob.isAlive())
            desired=Math.clamp((14f-mob.distanceTo(client.player))/10f,0,1);
        pressure+=Math.clamp(desired-pressure,-.055f,.1f);
        if (ticks > 0 && --ticks == 0) effect = 0;
        if (movementLocked() && !(client.level.getEntity(entityId) instanceof SleeplessMob mob && mob.isAlive()))
            effect = ticks = 0;
    }

    public static boolean full() {
        if (mode != Mode.FULL || level == null) return false;
        var mc=Minecraft.getInstance();
        return mc.level==level && mc.player!=null && mc.player.isAlive() && mc.gui.screen()==null
            && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity()==mc.player;
    }

    public static boolean monochrome() { return full() && (pressure>.6f || movementLocked() || impact()); }
    private static boolean impact() { return ticks>0 && effect>=HorrorPayload.HIT && effect!=HorrorPayload.PURSUIT; }
    public static SleeplessMob captor() {
        if (!movementLocked() || !full()) return null;
        return level.getEntity(entityId) instanceof SleeplessMob mob && mob.isAlive()
            && mob.distanceToSqr(Minecraft.getInstance().player)<31.36 ? mob : null;
    }
    public static float zoom(float partial) {
        float p=Math.clamp((initial-ticks+partial)/17f,0,1);
        return p*p*(3-2*p);
    }
    public static float fov(float base, float partial) {
        var mob=captor();
        if (mob!=null) {
            float distance=mob.distanceTo(Minecraft.getInstance().player);
            float close=(float)Math.toDegrees(2*Math.atan(.36*mob.getScale()/Math.max(.25,Math.hypot(distance,2.12*mob.getScale()-1.89)-.2)));
            return base+(Math.min(base,Math.max(close,15))-base)*zoom(partial);
        }
        if (!full()) return base;
        return Math.max(1f,base+pressure*4-(impact()?(effect==HorrorPayload.BREACH?21:8)*ticks/initial:0));
    }
    public static float jolt() {
        if (!full() || !impact()) return 0;
        return (effect==HorrorPayload.FALL?13f:effect==HorrorPayload.ECHO?-6f:4f)*ticks/initial;
    }

    static void render(GuiGraphicsExtractor gui) {
        if (mode==Mode.OFF || level==null || (ticks<=0 && pressure==0)) return;
        int w=gui.guiWidth(), h=gui.guiHeight();
        boolean strong=full();
        float intensity=monochrome()?0:Math.max(pressure*.48f, movementLocked()?.88f:effect==HorrorPayload.OMEN?.25f:0);
        for (int i=0; i<10 && intensity>0; i++) {
            int a=Math.round((strong?64:22)*intensity*(10-i)/10);
            int x=Math.max(1,w*(i+1)/65), y=Math.max(1,h*(i+1)/60);
            gui.fill(0,0,w,y,a<<24);
            gui.fill(0,h-y,w,h,a<<24);
            gui.fill(0,y,x,h-y,a<<24);
            gui.fill(w-x,y,w,h-y,a<<24);
        }
        if (strong && (movementLocked() || impact())) {
            for(int i=0;i<13;i++) {
                int y=Math.floorMod(i*53+(ticks/3)*19,Math.max(1,h));
                int x=Math.floorMod(i*83+ticks*9,Math.max(1,w));
                gui.fill(x,y,Math.min(w,x+w/3),y+1,0x32979797);
            }
        }
        if (!impact()) return;
        int color=((strong?154:58)*ticks/initial<<24)|0x76111B;
        gui.fill(0,0,w,5,color);
        gui.fill(0,h-7,w,h,color);
        for (int i=0;i<24;i++) {
            int x=(i*73%101)*w/101;
            int length=(i*19%27)+5;
            gui.fill(x,0,x+2,length,color);
            gui.fill(w-x-3,h-length/2,w-x,h,color);
        }
    }
}
