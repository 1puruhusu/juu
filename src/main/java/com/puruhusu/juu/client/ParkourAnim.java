package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.puruhusu.juu.ClientConfig;
import com.puruhusu.juu.Juu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/** 緊急回避・よじ登り・壁蹴りの動き（自分のプレイヤーの一人称と3人称）。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class ParkourAnim {
    enum Kind { NONE, DODGE, CLIMB, KICK }

    private static Kind kind = Kind.NONE;
    private static int age, length;
    /** 体から見た動きの向き（前が +forward、右が +side）。 */
    private static float forward, side;
    private static boolean pushed;

    static void start(Kind k, float forwardDir, float sideDir) {
        kind = k;
        age = 0;
        length = k == Kind.CLIMB ? 14 : 10;
        forward = forwardDir;
        side = sideDir;
    }

    static void tick() {
        if (kind != Kind.NONE && ++age >= length) kind = Kind.NONE;
    }

    static Kind kind() {
        return kind;
    }

    /** 進み具合 0〜1。 */
    static float progress(float partial) {
        return Mth.clamp((age + partial) / length, 0F, 1F);
    }

    /** 始まりと終わりで 0、途中で 1。 */
    static float weight(float partial) {
        float p = progress(partial);
        return kind == Kind.CLIMB ? Mth.clamp(Math.min(p * 5F, (1F - p) * 4F), 0F, 1F) : Mth.sin(p * Mth.PI);
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        if (kind == Kind.NONE || !ClientConfig.CAMERA_MOTION.get()) return;
        float partial = (float) event.getPartialTick();
        float w = weight(partial) * ClientConfig.CAMERA_STRENGTH.get().floatValue();
        float roll = 0F, pitch = 0F;
        switch (kind) {
            case DODGE -> {
                roll = 9F * side;
                pitch = 7F * forward;
            }
            case CLIMB -> {
                float p = progress(partial);
                pitch = p < 0.5F ? -7F : 12F;
                roll = 3F * Mth.sin(p * Mth.TWO_PI);
            }
            case KICK -> {
                roll = 8F;
                pitch = -5F;
            }
            default -> {
            }
        }
        event.setRoll(event.getRoll() + roll * w);
        event.setPitch(event.getPitch() + pitch * w * (1F - ClientEvents.aim(partial)));   // 構え中は狙いをずらさない
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hands(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (kind == Kind.NONE || player == null) return;
        float partial = event.getPartialTick();
        float w = weight(partial);
        if (kind == Kind.CLIMB) {   // 手に持った物は下ろし、両手で縁をつかんで体を引き上げる
            event.setCanceled(true);
            if (event.getHand() != InteractionHand.MAIN_HAND || player.isInvisible()) return;
            float p = progress(partial);
            float y = p < 0.3F ? Mth.lerp(p / 0.3F, -0.9F, -0.05F)
                    : p < 0.45F ? -0.05F : Mth.lerp((p - 0.45F) / 0.55F, -0.05F, -1.1F);
            int main = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            for (int hand : new int[]{1, -1}) {
                FirstPerson.arm(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), player,
                        main, hand == main, new Vector3f(0.34F * hand, y, -0.75F),
                        new Vector3f(0.52F * hand, y - 0.55F, -0.25F));
            }
        } else if (event.getHand() == InteractionHand.MAIN_HAND) {
            float aim = ClientEvents.aim(partial);
            PoseStack pose = event.getPoseStack();
            if (kind == Kind.DODGE) {
                pose.translate(-0.12F * side * w * (1F - aim), -0.1F * w * (1F - aim), 0.08F * forward * w * (1F - aim));
            } else {
                pose.translate(0F, -0.16F * w * (1F - aim), 0F);
            }
        }
    }

    /** 3人称: 体ごと傾ける。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeBody(RenderPlayerEvent.Pre event) {
        pushed = false;
        if (kind == Kind.NONE || event.getEntity() != Minecraft.getInstance().player) return;
        AbstractClientPlayer player = (AbstractClientPlayer) event.getEntity();
        float partial = event.getPartialTick();
        float w = weight(partial);
        float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        Vec3 f = Vec3.directionFromRotation(0F, yaw);
        Vec3 r = Vec3.directionFromRotation(0F, yaw + 90F);
        float lean = switch (kind) {   // 正で前傾
            case DODGE -> 28F * forward;
            case CLIMB -> 22F;
            case KICK -> -14F;
            default -> 0F;
        };
        float tilt = kind == Kind.DODGE ? 30F * side : 0F;   // 正で右へ
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pushed = true;
        pose.translate(0F, 0.9F, 0F);
        pose.mulPose(Axis.of(new Vector3f((float) r.x, 0F, (float) r.z)).rotationDegrees(-lean * w));
        pose.mulPose(Axis.of(new Vector3f((float) f.x, 0F, (float) f.z)).rotationDegrees(tilt * w));
        pose.translate(0F, -0.9F, 0F);
    }

    @SubscribeEvent
    public static void afterBody(RenderPlayerEvent.Post event) {
        if (pushed) event.getPoseStack().popPose();
        pushed = false;
    }

    private ParkourAnim() {
    }
}
