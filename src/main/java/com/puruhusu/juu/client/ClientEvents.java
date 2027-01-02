package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.puruhusu.juu.GunType;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.Network;
import com.puruhusu.juu.GunItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 射撃入力・照準・反動（クライアントのみ）。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    // models/item/rifle.json と合わせる値
    private static final float MODEL_SCALE = 0.8F;
    private static final float MODEL_TRANSLATE_Y = 1.0F;

    /** aim: 銃を構えている度合い。zoom: 右クリックで覗き込む度合い。 */
    private static float aim, aimO, zoom, zoomO;
    private static int raiseHold;
    private static boolean shotQueued;
    private static final Map<Item, Integer> COOLDOWN = new HashMap<>();
    private static boolean triggerHeld;
    private static float pendingPitch, pendingYaw, recover;

    /** 持っている銃の種類。銃でなければ小銃。 */
    static GunType held() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof GunItem gun ? gun.type : GunType.RIFLE;
    }

    static boolean scoped(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return held() == GunType.SNIPER && holdingRifle(mc.player) && mc.options.getCameraType().isFirstPerson()
                && Mth.lerp(partial, zoomO, zoom) > 0.9F;
    }

    static float aim(float partial) {
        return Mth.lerp(partial, aimO, aim);
    }

    private static boolean holdingRifle(LocalPlayer player) {
        return player != null && player.getMainHandItem().getItem() instanceof GunItem
                && !(player.getVehicle() instanceof com.puruhusu.juu.tank.TankEntity);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) return;

        boolean rifle = holdingRifle(player);
        boolean active = rifle && mc.screen == null && !player.isSpectator();
        ItemStack stack = player.getMainHandItem();

        boolean trigger = active && mc.options.keyAttack.isDown();
        boolean pressed = trigger && !triggerHeld;
        triggerHeld = trigger;
        GunType type = held();
        boolean loaded = GunItem.ammo(stack) > 0;
        boolean reloading = GunItem.reloadTicks(stack) > 0;
        // 一発ずつ装填する銃は、弾があれば途中で撃てる
        boolean ready = !reloading || type.shellByShell && loaded && (trigger || shotQueued);
        if (pressed && ready && loaded) shotQueued = true;   // 構えている途中に離しても1発は撃つ
        if (!active || !ready || !loaded) shotQueued = false;

        // 撃つときは必ず構える。撃ち終わってもしばらくは構えたまま
        if (!active) raiseHold = 0;
        else if (trigger && loaded || shotQueued) raiseHold = 10;
        else if (raiseHold > 0) raiseHold--;
        boolean looking = active && ready && mc.options.keyUse.isDown();
        boolean raised = looking || active && ready && raiseHold > 0;
        if (raised) player.setSprinting(false);
        aimO = aim;
        float step = type == GunType.SNIPER ? 0.2F : type == GunType.SMG ? 0.5F : 0.34F;
        aim = Mth.clamp(aim + (raised ? step : -step), 0F, 1F);
        zoomO = zoom;
        zoom = Mth.clamp(zoom + (looking ? 0.34F : -0.34F), 0F, 1F);

        while (ClientSetup.RELOAD.consumeClick()) {
            if (active) Network.CHANNEL.sendToServer(new Network.Action(true));
        }
        while (ClientSetup.MODE.consumeClick()) {
            if (active) Network.CHANNEL.sendToServer(new Network.Action(false));
        }

        Feedback.tick(player);
        COOLDOWN.replaceAll((item, ticks) -> Math.max(0, ticks - 1));
        int cooldown = rifle ? COOLDOWN.getOrDefault(stack.getItem(), 0) : 0;
        boolean wantsShot = shotQueued || trigger && type.auto && !GunItem.isSemi(stack);
        if (wantsShot && cooldown == 0 && ready && loaded && aim >= 1F) {
            boolean precise = looking;
            Network.CHANNEL.sendToServer(new Network.Fire(player.getYRot(), player.getXRot(), precise));
            float power = precise ? 0.7F : 1.0F;
            pendingPitch += type.recoil * power;
            pendingYaw += (player.getRandom().nextFloat() - 0.5F) * 0.4F * type.recoil * power;
            COOLDOWN.put(stack.getItem(), type.interval);
            shotQueued = false;
            Feedback.onShot(player);
            CameraMotion.onShot(player);
        } else if (pressed && ready && !loaded) {
            if (!player.getAbilities().instabuild && GunItem.reserve(player) == 0) {
                Feedback.play(Juu.DRY.get(), 1F);
            } else {
                Network.CHANNEL.sendToServer(new Network.Action(true));  // 空なら自動で装填
            }
        }

        applyRecoil(player);
    }

    /** 跳ね上がりを滑らかに適用し、撃ち終わったら半分ほど戻す。 */
    private static void applyRecoil(LocalPlayer player) {
        float kick = pendingPitch * 0.6F;
        float side = pendingYaw * 0.6F;
        pendingPitch -= kick;
        pendingYaw -= side;
        recover += kick * 0.5F;
        Item item = player.getMainHandItem().getItem();
        float back = COOLDOWN.getOrDefault(item, 0) == 0 ? recover * 0.2F : 0F;
        recover -= back;
        player.setXRot(Mth.clamp(player.getXRot() - kick + back, -90F, 90F));
        player.setYRot(player.getYRot() + side);
    }

    /** 小銃を持っている間は、左クリックで殴る・掘る動作をしない。 */
    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!holdingRifle(mc.player)) return;
        boolean onBlock = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
        // 右クリックは、ブロックを狙っているときだけ通常操作（扉・チェスト）を残す
        if (event.isAttack() || (event.isUseItem() && !onBlock)) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        float a = Mth.lerp((float) event.getPartialTick(), zoomO, zoom);
        if (a > 0F) event.setFOV(event.getFOV() / Mth.lerp(a, 1F, held().zoom));
    }

    /** 照準中は銃を画面中央に寄せ、照星の高さを視線に合わせる。 */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!holdingRifle(mc.player)) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            if (aim > 0F) event.setCanceled(true);
            return;
        }
        if (scoped(event.getPartialTick())) {
            event.setCanceled(true);
            return;
        }
        Feedback.drawingHand = true;
        float a = Mth.lerp(event.getPartialTick(), aimO, aim);
        int side = mc.player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float y = 0.52F - MODEL_TRANSLATE_Y / 16F - MODEL_SCALE * (held().sightY - 8F) / 16F;
        PoseStack pose = event.getPoseStack();
        steady(pose, mc.player, event.getPartialTick(), a);
        pose.translate(-0.56F * side * a, y * a, -0.3F * a);
        Feedback.animate(pose, event.getItemStack(), event.getPartialTick(), side, a);
        FirstPerson.render(event, side, a);
    }

    // 支える腕は伸ばして描くので、描画の前後で必ず元に戻す（モデルは全員で共有している）
    @SubscribeEvent
    public static void beforePlayer(RenderPlayerEvent.Pre event) {
        RiflePose.resetScale(event.getRenderer().getModel());
    }

    @SubscribeEvent
    public static void afterPlayer(RenderPlayerEvent.Post event) {
        RiflePose.resetScale(event.getRenderer().getModel());
    }

    /** 構え中に残す揺れの割合（歩行、振り向きの遅れ）。 */
    private static final float WALK_SWAY = 0.2F;
    private static final float TURN_SWAY = 0.3F;

    /** 標準の手の揺れを構えている分だけ弱める。歩行の揺れは一度止めて、小さくして足し直す。 */
    private static void steady(PoseStack pose, LocalPlayer player, float partial, float a) {
        float x = (player.getViewXRot(partial) - Mth.lerp(partial, player.xBobO, player.xBob)) * 0.1F;
        float y = (player.getViewYRot(partial) - Mth.lerp(partial, player.yBobO, player.yBob)) * 0.1F;
        float cut = a * (1F - TURN_SWAY);
        pose.mulPose(Axis.YP.rotationDegrees(-y * cut));
        pose.mulPose(Axis.XP.rotationDegrees(-x * cut));
        if (bobbingOff) {
            float walk = -(player.walkDist + (player.walkDist - player.walkDistO) * partial) * (float) Math.PI;
            float amount = Mth.lerp(partial, player.oBob, player.bob) * WALK_SWAY;
            pose.translate(Mth.sin(walk) * amount * 0.5F, -Math.abs(Mth.cos(walk) * amount), 0F);
        }
    }

    private static boolean bobbingOff;

    /** 構えている間は画面の歩行の揺れを止める（銃の小さな揺れは steady で足す）。設定はそのフレームの描画の間だけ変えて、すぐ戻す。 */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            if (aim > 0.5F && holdingRifle(mc.player) && mc.options.bobView().get()) {
                mc.options.bobView().set(false);
                bobbingOff = true;
            }
        } else if (bobbingOff) {
            mc.options.bobView().set(true);
            bobbingOff = false;
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Feedback.drawingHand = false;
    }

    @SubscribeEvent
    public static void onCrosshair(RenderGuiOverlayEvent.Pre event) {
        if (aim > 0.5F && event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) {
            event.setCanceled(true);
        }
    }
}
