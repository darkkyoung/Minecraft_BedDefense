package com.darkkyoung.beddefense.client;

import com.darkkyoung.beddefense.network.HorrorPayload;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.network.chat.Component;

public final class HorrorCues {
    private enum Mode { FULL, REDUCED, OFF }
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("beddefense-horror-fx.txt");
    private static Mode mode = load();
    private static int effect, entityId, ticks, initial;
    private static net.minecraft.client.multiplayer.ClientLevel level;
    private static net.minecraft.client.player.LocalPlayer savedPlayer;
    private static float yaw, pitch;

    private HorrorCues() {}
    private static Mode load() {
        try { return Mode.valueOf(Files.readString(CONFIG).strip()); }
        catch (java.io.IOException | IllegalArgumentException ignored) { return Mode.FULL; }
    }
    static void toggle(Minecraft client) {
        restore();
        mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
        try { Files.createDirectories(CONFIG.getParent()); Files.writeString(CONFIG, mode.name()); }
        catch (java.io.IOException ignored) {}
        client.gui.hud.setOverlayMessage(Component.translatable("beddefense.horror.fx." + mode.name().toLowerCase(java.util.Locale.ROOT)), false);
    }
    static void receive(HorrorPayload payload, Minecraft client) {
        if (client.player == null || client.level == null) return;
        restore();
        effect = payload.phase();
        entityId = payload.entityId();
        initial = ticks = Math.clamp(payload.ticks(), 0, 80);
        level = client.level;
    }
    public static boolean movementLocked() { return effect == HorrorPayload.GRIP && ticks > 0; }
    static void tick(Minecraft client) {
        if (client.player == null || !client.player.isAlive() || level != client.level || ticks <= 0) {
            restore();
            effect = ticks = 0;
            level = null;
            return;
        }
        if (effect == HorrorPayload.GRIP && mode == Mode.FULL && client.gui.screen() == null) {
            var mob = client.level.getEntity(entityId);
            if (mob != null && mob.distanceToSqr(client.player) < 16) {
                if (savedPlayer == null) {
                    savedPlayer = client.player; yaw = savedPlayer.getYRot(); pitch = savedPlayer.getXRot();
                }
                savedPlayer.lookAt(Anchor.EYES, mob.getEyePosition());
            } else if (savedPlayer != null) restore();
        }
        if (--ticks == 0) restore();
    }
    private static void restore() {
        if (savedPlayer == null) return;
        if (savedPlayer.isAlive() && Minecraft.getInstance().player == savedPlayer && Minecraft.getInstance().level == level) {
            savedPlayer.setYRot(yaw);
            savedPlayer.setXRot(pitch);
        }
        savedPlayer = null;
    }
    static void render(GuiGraphicsExtractor gui) {
        if (ticks <= 0 || mode == Mode.OFF) return;
        int w = gui.guiWidth(), h = gui.guiHeight();
        if (effect == HorrorPayload.OMEN) {
            int alpha = 22 * ticks / Math.max(1, initial);
            gui.fill(0, 0, w, h, (alpha << 24) | 0x102D3F);
        } else if (effect == HorrorPayload.GRIP) {
            gui.fill(0, 0, w, h, mode == Mode.FULL ? 0x730A0B10 : 0x36131018);
            if (mode != Mode.FULL) return;
            float progress=1f-ticks/(float)Math.max(1,initial);
            float zoom=Math.clamp(progress*2.4f,0f,1f);
            zoom=zoom*zoom*(3f-2f*zoom);
            int size = Math.max(24, Math.round(Math.min(w,h)*(.28f+.50f*zoom)));
            int offsetX=Math.round((float)Math.sin(ticks*.83f)*2f*zoom);
            int offsetY=Math.round((float)Math.sin(ticks*.46f)*2f*zoom);
            gui.blit(GuiPipeline.TEXTURED, HorrorRenderer.STALKER, (w - size) / 2+offsetX, (h - size) / 2+offsetY,
                8, 8, size, size, 8, 8, 64, 64);
            // Sparse scanlines move once every eight ticks, with no full-bright flashing.
            for (int i = 0; i < 8; i++) {
                int y = Math.floorMod(i * 53 + (ticks / 8) * 19, h);
                gui.fill(0, y, w, y + 1, 0x259CABC1);
            }
        } else if (effect == HorrorPayload.HIT) {
            int alpha = (mode == Mode.FULL ? 152 : 58) * ticks / Math.max(1, initial);
            int color = (alpha << 24) | 0x852328;
            gui.fill(0, 0, w, 5, color);
            gui.fill(0, h - 8, w, h, color);
            gui.fill(0, 5, 6, h - 8, color);
            gui.fill(w - 6, 5, w, h - 8, color);
            if (mode == Mode.FULL) {
                gui.fill(w / 8, h - 20, w / 8 + 3, h, color);
                gui.fill((w * 7) / 8, h - 28, (w * 7) / 8 + 4, h, color);
            }
        }
    }
}
