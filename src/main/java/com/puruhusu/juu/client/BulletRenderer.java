package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.puruhusu.juu.BulletEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** 曳光（光る線）として描く。 */
public class BulletRenderer extends EntityRenderer<BulletEntity> {
    private static final double LENGTH = 4.0;
    private static final float WIDTH = 0.025F;

    public BulletRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(BulletEntity bullet, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        if (bullet.tickCount < 1) return;   // 目の前に線が出ないように
        Vec3 dir = bullet.getDeltaMovement().normalize();
        Vec3 tail = dir.scale(-LENGTH);
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-4) side = new Vec3(1, 0, 0);
        side = side.normalize().scale(WIDTH);
        Vec3 up = side.cross(dir).normalize().scale(WIDTH);

        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        ribbon(out, m, tail, side);
        ribbon(out, m, tail, up);
    }

    private static void ribbon(VertexConsumer out, Matrix4f m, Vec3 tail, Vec3 w) {
        Vec3 a = w, b = w.scale(-1), c = tail.subtract(w), d = tail.add(w);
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
