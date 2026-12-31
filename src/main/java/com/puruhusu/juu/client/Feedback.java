package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.Network;
import com.puruhusu.juu.RifleItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** 撃った瞬間の反応（音・閃光・煙・銃の動き）と、命中表示。 */
public final class Feedback {
    private static int flash, kick, kickO, marker, markerType;
    private static float sprint, sprintO;
    /** 命中通知を受けた回数（胴・頭・撃破）。テストでも参照する。 */
    static final int[] HITS = new int[3];
    static int shots;
    /** 一人称の手を描いている間だけ true。アイテム欄のアイコンは光らせない。 */
    static boolean drawingHand;

    public static void play(SoundEvent sound, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.getSoundManager().play(new EntityBoundSoundInstance(sound, SoundSource.PLAYERS,
                1.0F, pitch, mc.player, mc.player.getRandom().nextLong()));
    }

    /** サーバーの応答を待たず、引き金を引いた tick に反応を出す。 */
    static void onShot(LocalPlayer player) {
        shots++;
        flash = 1;
        kick = 3;
        play(Juu.SHOT.get(), 0.96F + player.getRandom().nextFloat() * 0.08F);
    }

    public static void onHit(int type) {
        if (type < 0 || type >= HITS.length) return;
        HITS[type]++;
        // 表示が新しいうちは、より重要な種類を上書きしない
        if (marker > 4 && type < markerType) return;
        markerType = type;
        marker = type == Network.HitMark.KILL ? 10 : 6;
        // 撃破は赤い印だけで知らせる（音は鳴らさない）
        if (type != Network.HitMark.KILL) {
            play(type == Network.HitMark.HEAD ? Juu.HEADSHOT.get() : Juu.HIT.get(), 1F);
        }
    }

    static void tick(LocalPlayer player) {
        if (flash > 0) flash--;
        kickO = kick;
        if (kick > 0) kick--;
        if (marker > 0) marker--;
        sprintO = sprint;
        sprint = Mth.clamp(sprint + (player.isSprinting() ? 0.25F : -0.25F), 0F, 1F);
    }

    static boolean showFlash(LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        return flash > 0 && entity != null && entity == mc.player
                && (drawingHand || !mc.options.getCameraType().isFirstPerson());
    }

    /** 一人称の銃の動き: 反動で下がる、装填で傾ける、走行中は下げる。 */
    static void animate(PoseStack pose, ItemStack stack, float partial, int side, float aim) {
        float k = Mth.lerp(partial, kickO, kick) / 3F;
        float s = Mth.lerp(partial, sprintO, sprint) * (1F - aim);
        float reload = 0F;
        int left = RifleItem.reloadTicks(stack);
        if (left > 0) {
            float done = Mth.clamp((RifleItem.RELOAD_TICKS - left + partial) / RifleItem.RELOAD_TICKS, 0F, 1F);
            reload = Mth.clamp(Math.min(done, 1F - done) * 5F, 0F, 1F);
        }
        // 銃のある位置を中心に回す
        float x = 0.56F * side, y = -0.52F, z = -0.72F;
        float hip = 1F - aim;   // 腰の位置では両手が見えるように少し持ち上げる
        pose.translate(x - (0.08F * hip + 0.2F * reload) * side,
                y + 0.12F * hip + 0.2F * reload - 0.08F * s,
                z - 0.1F * hip - 0.08F * reload + 0.07F * k * (1F - 0.5F * aim));
        pose.mulPose(Axis.XP.rotationDegrees(3F * k * (1F - 0.7F * aim) + 8F * reload - 12F * s));
        pose.mulPose(Axis.YP.rotationDegrees((22F * reload + 30F * s) * side));
        pose.mulPose(Axis.ZP.rotationDegrees(-22F * reload * side));
        pose.translate(-x, -y, -z);
    }

    static void drawHitMarker(GuiGraphics g, int width, int height) {
        if (marker <= 0) return;
        int color = markerType == Network.HitMark.KILL ? 0xFFFF3030
                : markerType == Network.HitMark.HEAD ? 0xFFFFD040 : 0xFFFFFFFF;
        int cx = width / 2, cy = height / 2;
        int length = markerType == Network.HitMark.BODY ? 3 : 5;
        for (int i = 3; i < 3 + length; i++) {
            for (int dx : new int[]{-i - 1, i}) {
                for (int dy : new int[]{-i - 1, i}) g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
            }
        }
    }
}
