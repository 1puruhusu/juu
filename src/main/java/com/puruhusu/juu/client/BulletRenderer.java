package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.puruhusu.juu.BulletEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** 曳光（光る線）。銃口から出て、少しずつ実際の弾道に重なる。 */
public class BulletRenderer extends EntityRenderer<BulletEntity> {
    private static final double LENGTH = 6.0;
    private static final double BLEND = 30.0;   // この距離で弾道に合流する
    private static final float WIDTH = 0.02F;

    /** 曳光を描いた回数。テストで参照する。 */
    static int drawn;

    public BulletRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(BulletEntity bullet, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        Vec3 spawn = bullet.spawnPos;
        if (spawn == null) return;
        Vec3 dir = bullet.getDeltaMovement().normalize();
        Vec3 here = new Vec3(Mth.lerp(partialTick, bullet.xOld, bullet.getX()),
                Mth.lerp(partialTick, bullet.yOld, bullet.getY()),
                Mth.lerp(partialTick, bullet.zOld, bullet.getZ()));
        double head = bullet.tickCount == 0 ? partialTick * BulletEntity.SPEED : here.distanceTo(spawn);
        if (bullet.tracerLimit < 0) {   // 最初の1回だけ、壁の手前までに制限する
            HitResult hit = bullet.level().clip(new ClipContext(spawn, spawn.add(dir.scale(64)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bullet));
            bullet.tracerLimit = hit.getType() == HitResult.Type.MISS ? 1.0E6 : hit.getLocation().distanceTo(spawn);
        }
        head = Math.min(head, bullet.tracerLimit);
        double tail = Math.max(0, head - LENGTH);
        if (head - tail < 0.1) return;

        Vec3 muzzle = muzzleOffset(bullet, partialTick);
        Vec3 a = point(spawn, dir, muzzle, tail).subtract(here);
        Vec3 b = point(spawn, dir, muzzle, head).subtract(here);

        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-4) side = new Vec3(1, 0, 0);
        side = side.normalize().scale(WIDTH);
        Vec3 up = side.cross(dir).normalize().scale(WIDTH);

        drawn++;
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        ribbon(out, m, a, b, side);
        ribbon(out, m, a, b, up);
    }

    private static Vec3 point(Vec3 spawn, Vec3 dir, Vec3 muzzle, double distance) {
        return spawn.add(dir.scale(distance)).add(muzzle.scale(Math.max(0, 1 - distance / BLEND)));
    }

    /** 弾の出発点（目の少し下）から見た、描画上の銃口の位置。 */
    private static Vec3 muzzleOffset(BulletEntity bullet, float partialTick) {
        Entity owner = bullet.level().getEntity(bullet.ownerId);
        if (owner == null) return Vec3.ZERO;
        Minecraft mc = Minecraft.getInstance();
        Vec3 look = owner.getViewVector(partialTick);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(look);
        if (owner == mc.player && mc.options.getCameraType().isFirstPerson()) {
            // 構えた銃の銃口は、視線の少し下で約1.8ブロック先
            return look.scale(1.8).add(up.scale(-0.05));
        }
        // 3人称: 右肩の前
        return look.scale(1.3).add(right.scale(0.2)).add(up.scale(-0.2));
    }

    private static void ribbon(VertexConsumer out, Matrix4f m, Vec3 from, Vec3 to, Vec3 w) {
        Vec3 a = to.add(w), b = to.subtract(w), c = from.subtract(w), d = from.add(w);
        // 裏面も見えるように両方の向きで出す
        for (Vec3 v : new Vec3[]{a, b, c, d, d, c, b, a}) {
            out.vertex(m, (float) v.x, (float) v.y, (float) v.z).color(255, 200, 90, 200).endVertex();
        }
    }

    @Override
    public ResourceLocation getTextureLocation(BulletEntity bullet) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
