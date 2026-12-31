package com.puruhusu.juu.client;

import com.puruhusu.juu.ClientConfig;
import com.puruhusu.juu.GunType;
import com.puruhusu.juu.Juu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

/** 射撃と着弾の映像効果。すべて見た目だけ（クライアント側のパーティクル）。 */
public final class Fx {
    private static final int MAX_HOLES = 200;
    private static final Deque<Particle> HOLES = new ArrayDeque<>();
    /** テストで参照する、出した効果の数。 */
    static int casings, impacts, holes;
    /** 銃身の熱（撃つと上がり、撃ち終わると煙になって冷める）。 */
    private static float heat;
    private static int quiet, light;
    private static float lightPower;

    private static boolean off() {
        return !ClientConfig.EFFECTS.get();
    }

    private static Particle spawn(SimpleParticleType type, Vec3 p, Vec3 v) {
        return Minecraft.getInstance().particleEngine.createParticle(type, p.x, p.y, p.z, v.x, v.y, v.z);
    }

    private static Vec3 jitter(RandomSource r, double s) {
        return new Vec3(r.nextGaussian() * s, r.nextGaussian() * s, r.nextGaussian() * s);
    }

    private static void smoke(Vec3 p, Vec3 v, float size, float alpha, int life, float shade) {
        if (spawn(Juu.FX_SMOKE.get(), p, v) instanceof FxParticles.Smoke s) s.setup(size, alpha, life, shade);
    }

    /** 視線を基準にした位置（前, 右, 上）。 */
    private static Vec3 local(LocalPlayer player, double forward, double right, double up) {
        Vec3 look = player.getViewVector(1F);
        Vec3 r = look.cross(new Vec3(0, 1, 0));
        r = r.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, player.getYRot() + 90F) : r.normalize();
        Vec3 u = r.cross(look);
        return player.getEyePosition().add(look.scale(forward)).add(r.scale(right)).add(u.scale(up));
    }

    private static boolean scopedOrAimed() {
        return ClientEvents.aim(1F) > 0.5F;
    }

    /** 撃った瞬間: 銃口の煙と火の粉、地面の土ぼこり、周りを照らす光。 */
    static void muzzle(LocalPlayer player, GunType type) {
        if (off()) return;
        RandomSource r = player.getRandom();
        boolean aimed = scopedOrAimed();
        boolean big = type == GunType.SNIPER || type == GunType.SHOTGUN;
        Vec3 look = player.getViewVector(1F);
        Vec3 muzzle = local(player, 1.8, aimed ? 0 : 0.28, aimed ? -0.1 : -0.2);
        for (int i = 0; i < (big ? 9 : 3); i++) {
            double speed = 0.04 + r.nextDouble() * (big ? 0.3 : 0.14);
            smoke(muzzle.add(jitter(r, 0.03)), look.scale(speed).add(jitter(r, 0.012)),
                    big ? 0.13F : 0.07F, big ? 0.6F : 0.4F, 14 + r.nextInt(big ? 24 : 12), 0.82F);
        }
        for (int i = 0; i < (big ? 10 : 3); i++) {
            if (spawn(Juu.FX_SPARK.get(), muzzle, look.scale(0.4 + r.nextDouble() * 0.5).add(jitter(r, 0.1)))
                    instanceof FxParticles.Spark s) s.setup(0.012F, 2 + r.nextInt(3));
        }
        // 低い位置で撃つと、爆風で足元の土が舞う
        ClientLevel level = player.clientLevel;
        Vec3 front = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(1.6));
        BlockPos below = BlockPos.containing(front.x, player.getY() - 0.2, front.z);
        BlockState ground = level.getBlockState(below);
        if ((big || player.isCrouching()) && ground.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            int color = ground.getMapColor(level, below).col;
            for (int i = 0; i < (type == GunType.SNIPER ? 16 : 8); i++) {
                Vec3 v = new Vec3(r.nextGaussian() * 0.08, 0.01 + r.nextDouble() * 0.03, r.nextGaussian() * 0.08);
                if (spawn(Juu.FX_SMOKE.get(), new Vec3(front.x, below.getY() + 1.1, front.z), v)
                        instanceof FxParticles.Smoke s) {
                    s.setup(0.2F, 0.6F, 25 + r.nextInt(25), 1F);
                    s.tint(color);
                }
            }
        }
        heat = Math.min(40F, heat + (big ? 9F : 1.2F));
        quiet = 0;
        light = 2;
        lightPower = big ? 1F : 0.6F;
    }

    /** 薬莢を右へ弾き出す。 */
    static void eject(LocalPlayer player, GunType type) {
        if (off()) return;
        RandomSource r = player.getRandom();
        boolean aimed = scopedOrAimed();
        Vec3 p = local(player, 0.62, aimed ? 0.08 : 0.3, aimed ? -0.14 : -0.2);
        Vec3 v = local(player, -0.01 + r.nextDouble() * 0.04, 0.13 + r.nextDouble() * 0.05,
                0.09 + r.nextDouble() * 0.05).subtract(player.getEyePosition())
                .add(player.getDeltaMovement().multiply(1, 0, 1));
        if (spawn(Juu.FX_CASING.get(), p, v) instanceof FxParticles.Casing c) {
            c.setup(type);
            casings++;
        }
    }

    static void tick(LocalPlayer player) {
        if (light > 0) light--;
        quiet++;
        if (quiet > 6 && heat > 6F && !off()) {   // 撃ち終わった銃口からうっすら煙
            boolean aimed = scopedOrAimed();
            smoke(local(player, 1.55, aimed ? 0 : 0.27, aimed ? -0.1 : -0.19),
                    jitter(player.getRandom(), 0.003).add(0, 0.012, 0), 0.025F, Math.min(0.35F, 0.15F + heat * 0.008F), 26, 0.9F);
        }
        heat = Math.max(0F, heat - 0.35F);
    }

    /** 閃光が周りを照らす強さ（暗いほど強い）。 */
    static float screenLight() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (light <= 0 || player == null) return 0F;
        BlockPos pos = BlockPos.containing(player.getEyePosition());
        ClientLevel level = player.clientLevel;
        float sky = level.getBrightness(LightLayer.SKY, pos) * (1F - level.getSkyDarken() / 15F);
        float bright = Math.max(level.getBrightness(LightLayer.BLOCK, pos), sky) / 15F;
        return lightPower * light / 2F * (0.04F + 0.2F * (1F - Mth.clamp(bright, 0F, 1F)));
    }

    /** 着弾。kind: 0=ブロック 1=生き物 2=水面 */
    public static void impact(int kind, Vec3 p, Vec3 incoming, Direction face, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || off()) return;
        impacts++;
        RandomSource r = level.random;
        Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        if (kind == 2) {
            for (int i = 0; i < 22; i++) {
                level.addParticle(ParticleTypes.SPLASH, p.x + r.nextGaussian() * 0.1, p.y + 0.1,
                        p.z + r.nextGaussian() * 0.1, 0, 0.2, 0);
            }
            for (int i = 0; i < 8; i++) {
                smoke(p.add(jitter(r, 0.05)), new Vec3(r.nextGaussian() * 0.015, 0.08 + r.nextDouble() * 0.14,
                        r.nextGaussian() * 0.015), 0.11F, 0.9F, 10 + r.nextInt(8), 1F);
            }
            level.playLocalSound(p.x, p.y, p.z, net.minecraft.sounds.SoundEvents.GENERIC_SPLASH,
                    SoundSource.BLOCKS, 0.5F, 1.5F, false);
            return;
        }
        if (kind == 1) {   // 生き物は控えめに、服のほこりだけ
            for (int i = 0; i < 5; i++) {
                smoke(p, incoming.scale(-0.04).add(jitter(r, 0.025)), 0.07F, 0.7F, 8 + r.nextInt(8), 0.55F);
            }
            return;
        }

        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        SoundType sound = state.getSoundType(level, pos, null);
        boolean metal = sound == SoundType.METAL || sound == SoundType.NETHERITE_BLOCK
                || sound == SoundType.ANVIL || sound == SoundType.COPPER || sound == SoundType.CHAIN;
        boolean stone = !metal && state.is(BlockTags.MINEABLE_WITH_PICKAXE);
        boolean soft = state.is(BlockTags.MINEABLE_WITH_SHOVEL);
        boolean wood = state.is(BlockTags.MINEABLE_WITH_AXE);
        int color = state.getMapColor(level, pos).col;
        Vec3 out = p.add(n.scale(0.04));

        // 破片
        BlockParticleOption chip = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < (soft ? 14 : 8); i++) {
            Vec3 v = n.scale(0.12 + r.nextDouble() * 0.2).add(jitter(r, 0.1));
            Particle bit = mc.particleEngine.createParticle(chip, out.x, out.y, out.z, 0, 0, 0);
            if (bit != null) {
                bit.setParticleSpeed(v.x, v.y + (soft ? 0.12 : 0.05), v.z);
                bit.scale(0.55F);
            }
        }
        // 土煙・粉
        for (int i = 0; i < (soft ? 9 : stone ? 6 : 3); i++) {
            Vec3 v = n.scale(0.03 + r.nextDouble() * (soft ? 0.14 : 0.08)).add(jitter(r, 0.015));
            if (spawn(Juu.FX_SMOKE.get(), out, v) instanceof FxParticles.Smoke s) {
                s.setup(soft ? 0.14F : 0.1F, soft ? 0.95F : 0.8F, 18 + r.nextInt(soft ? 30 : 20), 1.1F);
                s.tint(color);
            }
        }
        // 火花（金属は多く、石はときどき）
        int sparks = metal ? 16 : stone ? 3 + r.nextInt(4) : 0;
        for (int i = 0; i < sparks; i++) {
            Vec3 reflect = incoming.subtract(n.scale(2 * incoming.dot(n))).scale(0.25);
            if (spawn(Juu.FX_SPARK.get(), out, reflect.add(n.scale(0.15)).add(jitter(r, 0.18)))
                    instanceof FxParticles.Spark s) s.setup(0.016F, 4 + r.nextInt(8));
        }
        // 弾痕
        if (state.isSolidRender(level, pos) || metal || wood) {
            if (spawn(Juu.FX_HOLE.get(), p.add(n.scale(0.004 + r.nextDouble() * 0.002)), Vec3.ZERO)
                    instanceof FxParticles.Hole h) {
                h.setup(face, pos, wood ? 0.085F : 0.1F, wood ? 0x6B4A2A : 0xFFFFFF);
                HOLES.add(h);
                holes++;
                while (HOLES.size() > MAX_HOLES) HOLES.poll().remove();
            }
        }
        level.playLocalSound(p.x, p.y, p.z, sound.getBreakSound(), SoundSource.BLOCKS, 0.45F,
                1.5F + r.nextFloat() * 0.3F, false);
    }

    private Fx() {
    }
}
