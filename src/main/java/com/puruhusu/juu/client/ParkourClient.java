package com.puruhusu.juu.client;

import com.puruhusu.juu.ClientConfig;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.Network;
import com.puruhusu.juu.Parkour;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 緊急回避、壁蹴り、よじ登り。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class ParkourClient {
    /** 同じ方向キーをこの tick 以内に2回押すと緊急回避。 */
    private static final int DOUBLE_TAP = 7;

    private static boolean jumpWas;
    private static final boolean[] dirWas = new boolean[4];
    private static final int[] tapLeft = new int[4];
    private static int dodgeWait, climb, wallJumps, airTicks;
    private static Vec3 climbDir = Vec3.ZERO;
    private static double climbY;
    private static Direction lastWall;
    /** テストで参照する、各動作の回数。 */
    static int dodges, climbs, walljumps;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) return;
        boolean jump = mc.options.keyJump.isDown();
        boolean jumped = jump && !jumpWas;
        jumpWas = jump;
        // 方向キーの二度押し（前・後・左・右）
        KeyMapping[] keys = {mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight};
        int tapped = -1;
        for (int i = 0; i < keys.length; i++) {
            boolean down = keys[i].isDown() && mc.screen == null;
            if (tapLeft[i] > 0) tapLeft[i]--;
            if (down && !dirWas[i]) {
                if (tapLeft[i] > 0) tapped = i;
                tapLeft[i] = tapped == i ? 0 : DOUBLE_TAP;
            }
            dirWas[i] = down;
        }
        if (dodgeWait > 0) dodgeWait--;
        ParkourAnim.tick();

        boolean able = ClientConfig.PARKOUR.get() && mc.screen == null && player.isAlive() && !player.isSpectator()
                && !player.getAbilities().flying && !player.isPassenger() && !player.isInWater()
                && !player.isInLava() && !player.onClimbable() && !player.isFallFlying();
        if (!able) {
            climb = 0;
            return;
        }

        if (player.onGround()) {
            wallJumps = 0;
            lastWall = null;
            airTicks = 0;
        } else {
            airTicks++;
        }

        Vec3 forward = Vec3.directionFromRotation(0F, player.getYRot());
        Vec3 right = Vec3.directionFromRotation(0F, player.getYRot() + 90F);
        float ahead = player.input.forwardImpulse;

        if (climb > 0) {
            climbTick(player);
            return;
        }
        // 緊急回避: 二度押しした方向へ短く跳ぶ
        if (tapped >= 0 && dodgeWait == 0 && player.onGround()) {
            Vec3 dir = switch (tapped) {
                case 0 -> forward;
                case 1 -> forward.scale(-1);
                case 2 -> right.scale(-1);
                default -> right;
            };
            player.setDeltaMovement(dir.x * 0.85, 0.2, dir.z * 0.85);
            dodgeWait = 20;
            dodges++;
            ParkourAnim.start(ParkourAnim.Kind.DODGE, tapped == 0 ? 1 : tapped == 1 ? -1 : 0,
                    tapped == 2 ? -1 : tapped == 3 ? 1 : 0);
            return;
        }

        // よじ登り・乗り越え
        if (ahead > 0 && (jump && !player.onGround() || player.isSprinting() && player.horizontalCollision)) {
            double top = ledge(player, forward, jump ? 2.2 : 1.25);
            if (top > 0.65) {
                climb = 14;
                climbY = player.getY() + top;
                climbDir = forward;
                climbs++;
                ParkourAnim.start(ParkourAnim.Kind.CLIMB, 1, 0);
                send(Parkour.GRAB);
                step(player);
                return;
            }
        }

        if (!player.onGround()) {
            // 壁蹴り: 空中で壁に触れてジャンプ
            if (jumped && wallJumps < 3 && airTicks > 3) {
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    Vec3 n = Vec3.atLowerCornerOf(d.getNormal());
                    if (d == lastWall || !wall(player, n)) continue;
                    player.setDeltaMovement(-n.x * 0.42 + forward.x * 0.18, 0.48, -n.z * 0.42 + forward.z * 0.18);
                    lastWall = d;
                    wallJumps++;
                    walljumps++;
                    ParkourAnim.start(ParkourAnim.Kind.KICK, 0, 0);
                    send(Parkour.GRAB);
                    step(player);
                    break;
                }
            }
        }
    }

    private static void climbTick(LocalPlayer player) {
        climb--;
        if (player.getY() < climbY + 0.05) {
            player.setDeltaMovement(climbDir.x * 0.03, 0.27, climbDir.z * 0.03);
        } else {
            player.setDeltaMovement(climbDir.x * 0.25, 0.02, climbDir.z * 0.25);
            climb = Math.min(climb, 2);
        }
        player.resetFallDistance();
        if (climb == 0) send(Parkour.GRAB);
    }

    private static boolean wall(LocalPlayer player, Vec3 dir) {
        AABB box = player.getBoundingBox().move(dir.x * 0.25, 0.1, dir.z * 0.25).deflate(0, 0.1, 0);
        return !player.level().noCollision(player, box);
    }

    /** 正面の段差の高さ（足元から）。登れる場所がなければ -1。 */
    private static double ledge(LocalPlayer player, Vec3 dir, double max) {
        AABB ahead = player.getBoundingBox().move(dir.x * 0.45, 0, dir.z * 0.45);
        if (player.level().noCollision(player, ahead.move(0, 0.05, 0))
                && player.level().noCollision(player, ahead.move(0, 0.6, 0))) return -1;
        for (double h = 0.6; h <= max; h += 0.1) {
            if (player.level().noCollision(player, ahead.move(0, h, 0))
                    && !player.level().noCollision(player, ahead.move(0, h - 0.15, 0))
                    && player.level().noCollision(player, player.getBoundingBox().move(0, h, 0))) return h;
        }
        return -1;
    }

    private static void step(LocalPlayer player) {
        player.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 0.7F, 0.9F + player.getRandom().nextFloat() * 0.3F);
    }

    private static void send(int action) {
        Network.CHANNEL.sendToServer(new Network.Move(action));
    }

    private ParkourClient() {
    }
}
