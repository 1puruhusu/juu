package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.Network;
import com.puruhusu.juu.RifleItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 射撃入力・照準・反動（クライアントのみ）。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private static final float ZOOM = 1.6F;
    // models/item/rifle.json と合わせる値
    private static final float MODEL_SCALE = 0.8F;
    private static final float MODEL_SIGHT_Y = 12.0F;
    private static final float MODEL_TRANSLATE_Y = 1.0F;

    private static float aim, aimO;
    private static int cooldown;
    private static boolean triggerHeld;
    private static float pendingPitch, pendingYaw, recover;

    private static boolean holdingRifle(LocalPlayer player) {
        return player != null && player.getMainHandItem().getItem() instanceof RifleItem;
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

        aimO = aim;
        boolean aiming = active && mc.options.keyUse.isDown()
                && RifleItem.reloadTicks(stack) == 0 && !player.isSprinting();
        aim = Mth.clamp(aim + (aiming ? 0.34F : -0.34F), 0F, 1F);

        while (ClientSetup.RELOAD.consumeClick()) {
            if (active) Network.CHANNEL.sendToServer(new Network.Action(true));
        }
        while (ClientSetup.MODE.consumeClick()) {
            if (active) Network.CHANNEL.sendToServer(new Network.Action(false));
        }

        Feedback.tick(player);
        if (cooldown > 0) cooldown--;
        boolean trigger = active && mc.options.keyAttack.isDown();
        if (trigger && cooldown == 0 && !(RifleItem.isSemi(stack) && triggerHeld)
                && RifleItem.reloadTicks(stack) == 0) {
            if (RifleItem.ammo(stack) > 0) {
                Network.CHANNEL.sendToServer(
                        new Network.Fire(player.getYRot(), player.getXRot(), aiming));
                float power = aiming ? 0.7F : 1.0F;
                pendingPitch += 1.3F * power;
                pendingYaw += (player.getRandom().nextFloat() - 0.5F) * 0.9F * power;
                cooldown = RifleItem.FIRE_INTERVAL;
                Feedback.onShot(player, aiming);
            } else if (!triggerHeld) {
                if (!player.getAbilities().instabuild && RifleItem.reserve(player) == 0) {
                    Feedback.play(Juu.DRY.get(), 1F);
                } else {
                    Network.CHANNEL.sendToServer(new Network.Action(true));  // 空なら自動で装填
                }
            }
        }
        triggerHeld = trigger;

        applyRecoil(player);
    }

    /** 跳ね上がりを滑らかに適用し、撃ち終わったら半分ほど戻す。 */
    private static void applyRecoil(LocalPlayer player) {
        float kick = pendingPitch * 0.6F;
        float side = pendingYaw * 0.6F;
        pendingPitch -= kick;
        pendingYaw -= side;
        recover += kick * 0.5F;
        float back = cooldown == 0 ? recover * 0.2F : 0F;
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
        float a = Mth.lerp((float) event.getPartialTick(), aimO, aim);
        if (a > 0F) event.setFOV(event.getFOV() / Mth.lerp(a, 1F, ZOOM));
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
        Feedback.drawingHand = true;
        float a = Mth.lerp(event.getPartialTick(), aimO, aim);
        int side = mc.player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float y = 0.52F - MODEL_TRANSLATE_Y / 16F - MODEL_SCALE * (MODEL_SIGHT_Y - 8F) / 16F;
        PoseStack pose = event.getPoseStack();
        pose.translate(-0.56F * side * a, y * a, -0.3F * a);
        Feedback.animate(pose, event.getItemStack(), event.getPartialTick(), side, a);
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
