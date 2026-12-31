package com.puruhusu.juu.client;

import com.puruhusu.juu.ClientConfig;
import com.puruhusu.juu.Juu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 体の動きに合わせたカメラの傾き。見た目だけで、視線や弾の向きは変えない。
 * 覗いている間は、画面中央がずれない傾き（ロール）だけを残す。
 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class CameraMotion {
    private static float roll, pitch, turnRoll, shake;
    private static float dip, dipO, dipSpeed, fallSpeed;
    private static float lastYaw;
    private static long lastTime;

    static String state() {
        return String.format("roll=%.2f pitch=%.2f dip=%.2f", roll + turnRoll, pitch, dip);
    }

    static void onShot(LocalPlayer player) {
        shake += (player.getRandom().nextBoolean() ? 1F : -1F) * 0.5F;
    }

    /** 着地の沈み込み（ばねの動き）。 */
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) return;
        float vy = (float) (player.getY() - player.yo);
        if (player.onGround() && fallSpeed > 0.35F) dipSpeed += Math.min(fallSpeed * 2.5F, 4F);
        fallSpeed = player.onGround() || player.getAbilities().flying ? 0F : -vy;
        dipO = dip;
        dipSpeed = (dipSpeed - dip * 0.25F) * 0.6F;
        dip += dipSpeed;
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastTime) / 1.0E9F, 0.001F, 0.1F);
        lastTime = now;
        if (player == null || mc.getCameraEntity() != player || !ClientConfig.CAMERA_MOTION.get()) return;
        float partial = (float) event.getPartialTick();

        float yaw = player.getViewYRot(partial);
        float turnRate = Mth.clamp(Mth.wrapDegrees(yaw - lastYaw) / dt, -720F, 720F);   // 度/秒
        lastYaw = yaw;

        // 1 tick の移動量を、向きを基準にした左右と前後に分ける
        double vx = player.getX() - player.xo, vz = player.getZ() - player.zo;
        float sin = Mth.sin(yaw * Mth.DEG_TO_RAD), cos = Mth.cos(yaw * Mth.DEG_TO_RAD);
        float right = (float) (-cos * vx - sin * vz);
        float forward = (float) (-sin * vx + cos * vz);
        float up = player.onGround() ? 0F : (float) (player.getY() - player.yo);

        roll = smooth(roll, Mth.clamp(right * 9F, -4F, 4F), 8F, dt);
        turnRoll = smooth(turnRoll, Mth.clamp(turnRate * 0.01F, -3F, 3F), 6F, dt);
        pitch = smooth(pitch, Mth.clamp(forward * 5F - up * 4F, -4F, 4F), 6F, dt);
        shake = smooth(shake, 0F, 18F, dt);

        float strength = ClientConfig.CAMERA_STRENGTH.get().floatValue();
        float free = 1F - ClientEvents.aim(partial);   // 覗くほど上下の動きをなくす
        event.setRoll(event.getRoll() + (roll + turnRoll) * strength * (0.4F + 0.6F * free) + shake * strength);
        event.setPitch(event.getPitch() + (pitch + Mth.lerp(partial, dipO, dip)) * strength * free);
    }

    private static float smooth(float value, float target, float rate, float dt) {
        return value + (target - value) * (1F - (float) Math.exp(-rate * dt));
    }
}
