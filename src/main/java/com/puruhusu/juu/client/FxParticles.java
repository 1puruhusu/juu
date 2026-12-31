package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.puruhusu.juu.GunType;
import com.puruhusu.juu.Juu;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 煙・火花・薬莢・弾痕。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FxParticles {
    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(Juu.FX_SMOKE.get(), sprites -> provider(sprites, Smoke::new));
        event.registerSpriteSet(Juu.FX_SPARK.get(), sprites -> provider(sprites, Spark::new));
        event.registerSpriteSet(Juu.FX_CASING.get(), sprites -> provider(sprites, Casing::new));
        event.registerSpriteSet(Juu.FX_HOLE.get(), sprites -> provider(sprites, Hole::new));
    }

    private interface Factory {
        Base create(ClientLevel level, double x, double y, double z);
    }

    private static ParticleProvider<net.minecraft.core.particles.SimpleParticleType> provider(SpriteSet sprites,
                                                                                             Factory factory) {
        return (type, level, x, y, z, xd, yd, zd) -> {
            Base p = factory.create(level, x, y, z);
            p.pickSprite(sprites);
            p.setParticleSpeed(xd, yd, zd);
            return p;
        };
    }

    abstract static class Base extends TextureSheetParticle {
        Base(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        /** カメラ基準の4点を、両面に描く。 */
        final void quad(VertexConsumer out, Vec3[] c, float shade, float a, int light) {
            float[][] uv = {{getU0(), getV0()}, {getU0(), getV1()}, {getU1(), getV1()}, {getU1(), getV0()}};
            for (int i : new int[]{0, 1, 2, 3, 3, 2, 1, 0}) {
                out.vertex(c[i].x, c[i].y, c[i].z).uv(uv[i][0], uv[i][1])
                        .color(Math.min(1F, rCol * shade), Math.min(1F, gCol * shade), Math.min(1F, bCol * shade), a)
                        .uv2(light).endVertex();
            }
        }
    }

    /** 広がりながら薄くなり、ゆっくり上る煙や土ぼこり。 */
    static final class Smoke extends Base {
        private float startSize, startAlpha;

        Smoke(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
            friction = 0.84F;
            gravity = -0.025F;
            hasPhysics = false;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        }

        void setup(float size, float a, int life, float shade) {
            quadSize = startSize = size;
            alpha = startAlpha = a;
            lifetime = life;
            float s = Math.min(1F, shade * (0.9F + random.nextFloat() * 0.15F));
            setColor(s, s, s);
        }

        void tint(int rgb) {
            // 材質の色を、ほこりらしく少し白に寄せる
            setColor(Mth.lerp(0.3F, (rgb >> 16 & 255) / 255F, 0.8F), Mth.lerp(0.3F, (rgb >> 8 & 255) / 255F, 0.78F),
                    Mth.lerp(0.3F, (rgb & 255) / 255F, 0.74F));
        }

        @Override
        public void tick() {
            super.tick();
            float t = (float) age / lifetime;
            quadSize = startSize * (1F + 3.2F * (float) Math.sqrt(t));
            alpha = startAlpha * (float) Math.pow(1F - t, 1.2);
            oRoll = roll;
            roll += 0.012F;
        }
    }

    /** 進む向きに伸びる光の筋。 */
    static final class Spark extends Base {
        Spark(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
            friction = 0.88F;
            gravity = 0.9F;
        }

        void setup(float size, int life) {
            quadSize = size;
            lifetime = life;
            setColor(1F, 0.72F + random.nextFloat() * 0.25F, 0.3F + random.nextFloat() * 0.3F);
        }

        @Override
        protected int getLightColor(float partial) {
            return 0xF000F0;
        }

        @Override
        public void render(VertexConsumer out, Camera camera, float partial) {
            Vec3 here = new Vec3(Mth.lerp(partial, xo, x), Mth.lerp(partial, yo, y), Mth.lerp(partial, zo, z))
                    .subtract(camera.getPosition());
            Vec3 v = new Vec3(xd, yd, zd);
            Vec3 tail = here.subtract(v.scale(0.6));
            Vec3 side = v.cross(here);
            if (side.lengthSqr() < 1.0E-8) return;
            side = side.normalize().scale(quadSize);
            quad(out, new Vec3[]{here.add(side), tail.add(side), tail.subtract(side), here.subtract(side)},
                    1F, 1F - (float) age / lifetime * 0.6F, 0xF000F0);
        }
    }

    /** 回りながら落ちて、跳ねて転がる薬莢（立体）。 */
    static final class Casing extends Base {
        private float length, radius, spin, angle, oAngle, yawAngle;
        private int bounces;

        Casing(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
            friction = 0.99F;
            gravity = 1F;
            lifetime = 500;
            setSize(0.03F, 0.03F);
            spin = 0.6F + random.nextFloat() * 0.6F;
            yawAngle = random.nextFloat() * Mth.TWO_PI;
        }

        void setup(GunType type) {
            length = switch (type) {
                case SMG -> 0.04F;
                case RIFLE -> 0.065F;
                case SNIPER -> 0.095F;
                case SHOTGUN -> 0.08F;
            };
            radius = type == GunType.SHOTGUN ? 0.018F : type == GunType.SNIPER ? 0.012F : 0.009F;
            if (type == GunType.SHOTGUN) setColor(0.75F, 0.16F, 0.12F);
            else setColor(0.95F, 0.76F, 0.36F);
        }

        @Override
        public void tick() {
            double fall = yd;
            boolean air = !onGround;
            super.tick();
            oAngle = angle;
            if (onGround) {
                if (air && fall < -0.08 && bounces < 3) {
                    bounces++;
                    yd = -fall * 0.35;
                    xd *= 0.6;
                    zd *= 0.6;
                    spin *= 0.7F;
                    onGround = false;
                    level.playLocalSound(x, y, z, Juu.CASING.get(), SoundSource.PLAYERS, 0.5F / bounces,
                            0.9F + random.nextFloat() * 0.25F, false);
                } else {
                    angle = oAngle = 0F;   // 横に寝かせる
                    xd *= 0.5;
                    zd *= 0.5;
                }
            } else {
                angle += spin;
                yawAngle += 0.09F;
            }
        }

        @Override
        public void render(VertexConsumer out, Camera camera, float partial) {
            Vec3 c = new Vec3(Mth.lerp(partial, xo, x), Mth.lerp(partial, yo, y) + radius, Mth.lerp(partial, zo, z))
                    .subtract(camera.getPosition());
            float a = Mth.lerp(partial, oAngle, angle);
            Vec3 axis = new Vec3(Math.cos(yawAngle) * Math.cos(a), Math.sin(a), Math.sin(yawAngle) * Math.cos(a));
            Vec3 u = axis.cross(Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            Vec3 w = axis.cross(u);
            Vec3 h = axis.scale(length / 2);
            int light = getLightColor(partial);
            float fade = Math.min(1F, (lifetime - age) / 20F);
            for (int i = 0; i < 6; i++) {
                double t0 = i * Math.PI / 3, t1 = (i + 1) * Math.PI / 3;
                Vec3 p = u.scale(Math.cos(t0) * radius).add(w.scale(Math.sin(t0) * radius));
                Vec3 q = u.scale(Math.cos(t1) * radius).add(w.scale(Math.sin(t1) * radius));
                Vec3 normal = p.add(q).normalize();
                float shade = 0.55F + 0.45F * (float) Math.max(0, normal.y) + (i == 1 ? 0.3F : 0F);
                quad(out, new Vec3[]{c.add(p).add(h), c.add(p).subtract(h), c.add(q).subtract(h), c.add(q).add(h)},
                        shade, fade, light);
                Vec3 end = c.subtract(h);
                quad(out, new Vec3[]{end, end.add(p), end.add(q), end}, 0.8F, fade, light);
            }
        }
    }

    /** ブロックの面に貼る弾痕。ブロックが壊れたら消える。 */
    static final class Hole extends Base {
        private Direction face = Direction.UP;
        private BlockPos pos = BlockPos.ZERO;

        Hole(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
            lifetime = 1200;
            gravity = 0F;
            hasPhysics = false;
            roll = random.nextFloat() * Mth.TWO_PI;
        }

        void setup(Direction face, BlockPos pos, float size, int rgb) {
            this.face = face;
            this.pos = pos;
            quadSize = size * (0.85F + random.nextFloat() * 0.3F);
            setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (age++ >= lifetime || age % 10 == 0 && level.getBlockState(pos).isAir()) remove();
        }

        @Override
        public void render(VertexConsumer out, Camera camera, float partial) {
            Vec3 c = new Vec3(x, y, z).subtract(camera.getPosition());
            Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
            Vec3 a = face.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 b = n.cross(a);
            Vec3 u = a.scale(Math.cos(roll)).add(b.scale(Math.sin(roll))).scale(quadSize);
            Vec3 v = n.cross(u);
            int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.relative(face));
            quad(out, new Vec3[]{c.add(u).add(v), c.add(u).subtract(v), c.subtract(u).subtract(v),
                    c.subtract(u).add(v)}, 1F, Math.min(1F, (lifetime - age) / 100F), light);
        }
    }
}
