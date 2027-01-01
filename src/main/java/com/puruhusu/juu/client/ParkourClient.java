package com.puruhusu.juu.client;

import com.puruhusu.juu.ClientConfig;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.Network;
import com.puruhusu.juu.Parkour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** スライディング、緊急回避、壁走り、壁蹴り、よじ登り、受け身。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class ParkourClient {
    private static final int SLIDE_TICKS = 14, WALLRUN_TICKS = 24;

    private static boolean jumpWas, sneakWas, dodgeWas;
    private static int slide, slideWait, dodgeWait, rollArmed, climb, wallRun, wallJumps, rollAnim, airTicks;
    private static Vec3 slideDir = Vec3.ZERO, climbDir = Vec3.ZERO;
    private static double climbY, lastFall;
    private static Direction lastWall;
    private static float lean, leanO, leanTarget;
    /** テストで参照する、各動作の回数。 */
    static int slides, dodges, climbs, wallRuns, walljumps, rolls;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) return;
        boolean jump = mc.options.keyJump.isDown(), sneak = mc.options.keyShift.isDown();
        boolean dodge = ClientSetup.DODGE.isDown();
        boolean jumped = jump && !jumpWas, sneaked = sneak && !sneakWas, dodged = dodge && !dodgeWas;
        jumpWas = jump;
        sneakWas = sneak;
        dodgeWas = dodge;

        leanO = lean;
        lean += (leanTarget - lean) * 0.25F;
        leanTarget = 0F;
        if (rollAnim > 0) rollAnim--;
        if (slideWait > 0) slideWait--;
        if (dodgeWait > 0) dodgeWait--;
        if (rollArmed > 0) rollArmed--;

        boolean able = ClientConfig.PARKOUR.get() && mc.screen == null && player.isAlive() && !player.isSpectator()
                && !player.getAbilities().flying && !player.isPassenger() && !player.isInWater()
                && !player.isInLava() && !player.onClimbable() && !player.isFallFlying();
        if (!able) {
            endSlide(player);
            climb = 0;
            return;
        }

        if (player.onGround()) {
            wallJumps = 0;
            wallRun = 0;
            lastWall = null;
            if (airTicks > 3 && rollArmed > 0 && lastFall > 2.5) land(player);
            airTicks = 0;
        } else {
            airTicks++;
            lastFall = player.fallDistance;
        }

        Vec3 forward = Vec3.directionFromRotation(0F, player.getYRot());
        Vec3 right = Vec3.directionFromRotation(0F, player.getYRot() + 90F);
        float ahead = player.input.forwardImpulse;

        if (climb > 0) {
            climbTick(player);
            return;
        }
        if (slide > 0) {
            slideTick(player, jumped);
            return;
        }

        // 緊急回避: 入力している方向（なければ後ろ）へ短く跳ぶ
        if (dodged && dodgeWait == 0 && player.onGround()) {
            Vec3 dir = forward.scale(Math.signum(ahead)).add(right.scale(-Math.signum(player.input.leftImpulse)));
            dir = dir.lengthSqr() < 0.01 ? forward.scale(-1) : dir.normalize();
            player.setDeltaMovement(dir.x * 0.85, 0.2, dir.z * 0.85);
            dodgeWait = 20;
            dodges++;
            return;
        }
        // スライディング: 走っている最中にしゃがむ
        if (sneaked && player.onGround() && player.isSprinting() && slideWait == 0) {
            slide = SLIDE_TICKS;
            slideDir = forward;
            player.setForcedPose(Pose.SWIMMING);
            send(Parkour.SLIDE_START);
            slides++;
            return;
        }
        // 受け身の構え: 落下中にしゃがむ
        if (sneaked && !player.onGround() && player.fallDistance > 1.5F) {
            rollArmed = 14;
            send(Parkour.ROLL);
        }

        // よじ登り・乗り越え
        if (ahead > 0 && (jump && !player.onGround() || player.isSprinting() && player.horizontalCollision)) {
            double top = ledge(player, forward, jump ? 2.2 : 1.25);
            if (top > 0.65) {
                climb = 14;
                climbY = player.getY() + top;
                climbDir = forward;
                climbs++;
                send(Parkour.GRAB);
                step(player);
                return;
            }
        }

        if (!player.onGround()) {
            int side = wall(player, right) ? 1 : wall(player, right.scale(-1)) ? -1 : 0;
            // 壁走り: 走って跳び、ジャンプを押したまま横の壁に沿う
            if (side != 0 && jump && ahead > 0 && airTicks > 2 && wallRun < WALLRUN_TICKS
                    && player.getDeltaMovement().y < 0.15 && player.getDeltaMovement().horizontalDistance() > 0.1) {
                if (wallRun++ == 0) {
                    wallRuns++;
                    send(Parkour.GRAB);
                }
                if (wallRun % 5 == 1) step(player);
                Vec3 into = right.scale(side * 0.06);
                player.setDeltaMovement(forward.x * 0.3 + into.x, wallRun < 8 ? 0.03 : -0.04, forward.z * 0.3 + into.z);
                leanTarget = -9F * side;
                return;
            }
            // 壁蹴り: 空中で壁に触れてジャンプ
            if (jumped && wallJumps < 3 && airTicks > 3) {
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    Vec3 n = Vec3.atLowerCornerOf(d.getNormal());
                    if (d == lastWall || !wall(player, n)) continue;
                    player.setDeltaMovement(-n.x * 0.42 + forward.x * 0.18, 0.48, -n.z * 0.42 + forward.z * 0.18);
                    lastWall = d;
                    wallJumps++;
                    walljumps++;
                    wallRun = WALLRUN_TICKS;
                    send(Parkour.GRAB);
                    step(player);
                    break;
                }
            }
        }
    }

    private static void slideTick(LocalPlayer player, boolean jumped) {
        double speed = 0.62 * Math.pow(0.95, SLIDE_TICKS - slide);
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(slideDir.x * speed, v.y, slideDir.z * speed);
        leanTarget = 4F;
        if (slide % 3 == 0) dust(player, 2);
        slide--;
        if (jumped && player.onGround()) {   // ジャンプで勢いを残して抜ける
            player.setDeltaMovement(slideDir.x * speed, 0.42, slideDir.z * speed);
            endSlide(player);
        } else if (slide == 0 || player.horizontalCollision) {
            endSlide(player);
        }
    }

    private static void endSlide(LocalPlayer player) {
        if (player.getForcedPose() != Pose.SWIMMING) return;
        slide = 0;
        slideWait = 16;
        player.setForcedPose(null);
        send(Parkour.SLIDE_END);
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

    private static void land(LocalPlayer player) {
        rollArmed = 0;
        rollAnim = 10;
        rolls++;
        Vec3 f = Vec3.directionFromRotation(0F, player.getYRot());
        player.setDeltaMovement(f.x * 0.45, player.getDeltaMovement().y, f.z * 0.45);
        dust(player, 12);
        step(player);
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

    private static void dust(LocalPlayer player, int count) {
        BlockState ground = player.level().getBlockState(player.getOnPos());
        if (ground.isAir()) return;
        for (int i = 0; i < count; i++) {
            player.level().addParticle(new net.minecraft.core.particles.BlockParticleOption(
                            net.minecraft.core.particles.ParticleTypes.BLOCK, ground),
                    player.getX() + player.getRandom().nextGaussian() * 0.25, player.getY() + 0.1,
                    player.getZ() + player.getRandom().nextGaussian() * 0.25, 0, 0.1, 0);
        }
    }

    private static void send(int action) {
        Network.CHANNEL.sendToServer(new Network.Move(action));
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick();
        float strength = ClientConfig.CAMERA_MOTION.get() ? ClientConfig.CAMERA_STRENGTH.get().floatValue() : 0F;
        event.setRoll(event.getRoll() + Mth.lerp(partial, leanO, lean) * strength);
        if (rollAnim > 0) {   // 受け身: 前へ沈んで戻る
            float t = 1F - (rollAnim - partial) / 10F;
            event.setPitch(event.getPitch() + Mth.sin(Mth.clamp(t, 0F, 1F) * Mth.PI) * 32F * strength);
        }
    }

    private ParkourClient() {
    }
}
