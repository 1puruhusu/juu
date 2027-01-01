package com.puruhusu.juu.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.gear.Gear;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** 暗視装置、双眼鏡の測距、GPS の表示。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class GearClient {
    static final KeyMapping NVG_KEY = new KeyMapping("key.juu.night_vision", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_N, "key.categories.juu");
    static boolean nightVision;
    private static Vec3 waypoint;

    /** GPS: 見ている地点を目標にする。しゃがみながらなら消す。 */
    public static void mark() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        if (player.isCrouching()) {
            waypoint = null;
        } else {
            HitResult hit = player.pick(512, 1F, false);
            if (hit.getType() != HitResult.Type.MISS) waypoint = hit.getLocation();
        }
        player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.5F, 1.8F);
    }

    private static boolean has(LocalPlayer player, Item item) {
        return player.getInventory().contains(new net.minecraft.world.item.ItemStack(item))
                || player.getOffhandItem().is(item);
    }

    private static boolean canSee(LocalPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(Gear.HELMET.get()) && has(player, Gear.NVG.get());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            nightVision = false;
            waypoint = null;
            return;
        }
        while (NVG_KEY.consumeClick()) {
            if (!nightVision && !canSee(player)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.juu.nvg"), true);
                continue;
            }
            toggle(player, !nightVision);
        }
        if (nightVision && (!canSee(player) || !player.isAlive())) toggle(player, false);
        if (nightVision) {   // 見え方だけの効果（自分の画面の中だけ）
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
        }
    }

    private static void toggle(LocalPlayer player, boolean on) {
        nightVision = on;
        if (!on) player.removeEffect(MobEffects.NIGHT_VISION);
        player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.5F, on ? 1.4F : 0.8F);
    }

    private static boolean scoping(LocalPlayer player) {
        return player.isUsingItem() && player.getUseItem().is(Gear.BINOCULARS.get());
    }

    @SubscribeEvent
    public static void fov(ComputeFovModifierEvent event) {
        if (event.getPlayer() == Minecraft.getInstance().player && scoping((LocalPlayer) event.getPlayer())) {
            event.setNewFovModifier(0.14F);
        }
    }

    private static void nightOverlay(GuiGraphics g, int width, int height) {
        g.fill(0, 0, width, height, 0x3818FF40);
        for (int y = 0; y < height; y += 3) g.fill(0, y, width, y + 1, 0x22000000);
        vignette(g, width / 2, height / 2, width, height, (int) (height * 0.62F));
    }

    private static void vignette(GuiGraphics g, int cx, int cy, int width, int height, int r) {
        for (int y = 0; y < height; y++) {
            int dy = y - cy;
            int half = Math.abs(dy) < r ? (int) Math.sqrt(r * r - dy * dy) : 0;
            g.fill(0, y, Math.max(0, cx - half), y + 1, 0xF0000000);
            g.fill(Math.min(width, cx + half), y, width, y + 1, 0xF0000000);
        }
    }

    private static void binocularOverlay(GuiGraphics g, Font font, LocalPlayer player, int width, int height) {
        int cx = width / 2, cy = height / 2;
        vignette(g, cx, cy, width, height, (int) (height * 0.47F));
        g.fill(cx - 12, cy, cx + 13, cy + 1, 0xC0000000);
        g.fill(cx, cy - 12, cx + 1, cy + 13, 0xC0000000);
        HitResult hit = player.pick(512, 1F, false);
        String range = hit.getType() == HitResult.Type.MISS ? "--- m"
                : String.format("%.0f m", hit.getLocation().distanceTo(player.getEyePosition()));
        g.drawCenteredString(font, range, cx, cy + 20, 0xFFE060);
        g.drawCenteredString(font, bearing(player), cx, cy - 30, 0xFFFFFF);
    }

    private static String bearing(LocalPlayer player) {
        float deg = Mth.positiveModulo(player.getYRot() + 180F, 360F);   // 北を 0 度
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        return String.format("%03.0f° %s", deg, I18n.get("hud.juu.dir." + names[Math.round(deg / 45F) % 8]));
    }

    private static void gpsOverlay(GuiGraphics g, Font font, LocalPlayer player, int width) {
        g.drawCenteredString(font, bearing(player), width / 2, 6, 0xFFFFFF);
        g.drawString(font, String.format("X %d  Y %d  Z %d", player.getBlockX(), player.getBlockY(),
                player.getBlockZ()), 6, 6, 0xA0FFA0);
        if (waypoint == null) return;
        Vec3 to = waypoint.subtract(player.position());
        float want = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90F;
        float turn = Mth.wrapDegrees(want - player.getYRot());
        String arrow = Math.abs(turn) < 10 ? "▲" : turn > 0 ? "▶" : "◀";
        g.drawString(font, I18n.get("hud.juu.waypoint", (int) to.horizontalDistance()) + " " + arrow, 6, 18, 0xFFE060);
    }

    @Mod.EventBusSubscriber(modid = Juu.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(NVG_KEY);
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerBelowAll("gear", (gui, g, partial, width, height) -> {
                Minecraft mc = Minecraft.getInstance();
                LocalPlayer player = mc.player;
                if (player == null || mc.options.hideGui) return;
                boolean first = mc.options.getCameraType().isFirstPerson();
                if (nightVision && first) nightOverlay(g, width, height);
                if (scoping(player) && first) binocularOverlay(g, mc.font, player, width, height);
                else if (has(player, Gear.GPS.get())) gpsOverlay(g, mc.font, player, width);
            });
        }
    }

    private GearClient() {
    }
}
