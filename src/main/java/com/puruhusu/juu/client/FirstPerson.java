package com.puruhusu.juu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.puruhusu.juu.GunType;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.GunItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称の両腕と、装填中の弾倉・遊底の動き。座標はモデルの px（x右 y上 z後ろ）。 */
final class FirstPerson {
    private static final Vector3f GRIP = new Vector3f(8.2F, 5.4F, 14.4F);

    /** 銃ごとの手の位置と、送り機構を引く量。 */
    private record Hold(Vector3f guard, Vector3f magHold, Vector3f handle, float travel) {
    }

    private static Hold hold(GunType type) {
        return switch (type) {
            case RIFLE -> new Hold(new Vector3f(7.6F, 7.9F, 1.2F), new Vector3f(7.4F, 3.2F, 7.4F),
                    new Vector3f(9.0F, 10.0F, 10.6F), 1.6F);
            case SMG -> new Hold(new Vector3f(7.6F, 7.9F, 2.6F), new Vector3f(7.4F, 3.4F, 7.6F),
                    new Vector3f(6.8F, 10.4F, 4.0F), 1.4F);
            case SNIPER -> new Hold(new Vector3f(7.6F, 7.6F, 2.0F), new Vector3f(7.4F, 5.6F, 9.4F),
                    new Vector3f(9.8F, 9.0F, 13.0F), 2.6F);
            case SHOTGUN -> new Hold(new Vector3f(7.6F, 7.0F, 0.4F), new Vector3f(7.6F, 6.6F, 9.0F),
                    new Vector3f(7.6F, 7.0F, 0.4F), 3.0F);
        };
    }

    static ResourceLocation part(GunType type, String name) {
        return new ResourceLocation(Juu.MODID, "item/" + type.id + "_" + name);
    }

    /** 装填中や次弾を送る間の一人称では、弾倉と送り機構を外したモデルにして、別に描く。 */
    static boolean detached(ItemStack stack, LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        return Feedback.drawingHand && entity != null && entity == mc.player
                && (GunItem.reloadTicks(stack) > 0 || Feedback.pull(mc.getFrameTime()) >= 0F);
    }

    static void render(RenderHandEvent event, int side, float aim) {
        AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isInvisible()) return;
        ItemStack stack = event.getItemStack();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        float equip = event.getEquipProgress();
        GunType type = ClientEvents.held();
        Hold hold = hold(type);

        Vector3f left = new Vector3f(hold.guard);
        Vector3f right = new Vector3f(GRIP);
        Vector3f mag = new Vector3f();
        float pull = 0F;
        int ticks = GunItem.reloadTicks(stack);
        float cycle = Feedback.pull(Minecraft.getInstance().getFrameTime());
        if (ticks > 0) {
            float p = Mth.clamp((type.reloadTicks - ticks + event.getPartialTick()) / type.reloadTicks, 0F, 1F);
            if (type.shellByShell) {
                // 一発ずつ: 左手が下の装填口へ弾を押し込む
                float push = ease(p, 0F, 0.6F) * (1F - ease(p, 0.75F, 1F));
                left.set(hold.magHold).add(0F, -3F * (1F - push), 0F);
            } else {
                // 弾倉: 抜いて下へ → 新しいものを差す → 送り機構を引く
                float down = p < 0.32F ? ease(p, 0.12F, 0.32F) : 1F - ease(p, 0.38F, 0.55F);
                mag.set(-2F * down, -6.5F * down, -2F * down);
                pull = p < 0.82F ? ease(p, 0.74F, 0.82F) : 1F - ease(p, 0.82F, 0.9F);
                Vector3f magHand = new Vector3f(hold.magHold).add(mag);
                Vector3f handle = new Vector3f(hold.handle).add(0F, 0F, hold.travel * pull);
                if (p < 0.6F) left.lerp(magHand, ease(p, 0F, 0.12F));
                else if (p < 0.88F) left.set(magHand).lerp(handle, ease(p, 0.6F, 0.74F));
                else left.set(handle).lerp(hold.guard, ease(p, 0.88F, 1F));
            }
        } else if (cycle >= 0F) {
            pull = cycle;
            if (type == GunType.SHOTGUN) left.add(0F, 0F, hold.travel * pull);   // 左手が前後に動かす
            else right.lerp(new Vector3f(hold.handle).add(0F, 0F, hold.travel * pull), Math.min(1F, pull * 3F));
        }
        if (ticks > 0 || cycle >= 0F) {
            drawPart(pose, buffers, light, stack, side, equip, part(type, "mag"), mag);
            drawPart(pose, buffers, light, stack, side, equip, part(type, "bolt"), new Vector3f(0F, 0F, hold.travel * pull));
        }

        // 照準中は腕が視界を塞がないように、手と肘を下げる
        right.add(0F, -1.5F * aim, 0F);
        left.add(0F, -3.5F * aim, 0F);
        arm(pose, buffers, light, player, side, true,
                view(right, side, equip), view(new Vector3f(8F + 9F * side, -4F - 12F * aim, 27F), side, equip));
        arm(pose, buffers, light, player, side, false,
                view(left, side, equip), view(new Vector3f(8F - 13F * side, -3F - 16F * aim, 15F), side, equip));
    }

    private static float ease(float p, float from, float to) {
        float x = Mth.clamp((p - from) / (to - from), 0F, 1F);
        return x * x * (3F - 2F * x);
    }

    /** モデルの px を、手を描く座標系に変換する（models/item の display と合わせる）。 */
    private static Vector3f view(Vector3f px, int side, float equip) {
        return new Vector3f(0.56F * side + 0.8F * (px.x / 16F - 0.5F),
                -0.52F - 0.6F * equip + 1F / 16F + 0.8F * (px.y / 16F - 0.5F),
                -0.72F + 0.8F * (px.z / 16F - 0.5F));
    }

    private static void drawPart(PoseStack pose, MultiBufferSource buffers, int light, ItemStack stack,
                             int side, float equip, ResourceLocation model, Vector3f offset) {
        Minecraft mc = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(0.56F * side + 0.05F * offset.x, -0.52F - 0.6F * equip + 0.05F * offset.y,
                -0.72F + 0.05F * offset.z);
        mc.getItemRenderer().render(stack, side > 0 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                        : ItemDisplayContext.FIRST_PERSON_LEFT_HAND, side < 0, pose, buffers, light,
                OverlayTexture.NO_OVERLAY, mc.getModelManager().getModel(model));
        pose.popPose();
    }

    /** プレイヤーの腕を、手の位置から肘の方向へ向けて描く。 */
    private static void arm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                            int side, boolean main, Vector3f hand, Vector3f elbow) {
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher()
                .<AbstractClientPlayer>getRenderer(player);
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        boolean right = main == (side > 0);
        boolean slim = "slim".equals(player.getModelName());
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;

        Vector3f toShoulder = new Vector3f(elbow).sub(hand).normalize();
        Vector3f down = new Vector3f(toShoulder).negate();   // 腕のモデルは肩から +Y が手の向き
        // 太さと長さは、3人称の「銃に対する腕の比率」に合わせる（支える腕は 1.35 倍の長さ）
        float total = main ? 0.86F : 1.16F;
        float length = total - 0.12F;   // 先端は手の位置より少し先に出る
        pose.pushPose();
        pose.translate(hand.x + toShoulder.x * length, hand.y + toShoulder.y * length,
                hand.z + toShoulder.z * length);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), down));
        pose.scale(1.15F, total / (12F / 16F), 1.15F);
        // 腕の箱の中心と肩側の端を原点に合わせる
        float centre = (slim ? 0.5F : 1F) * (right ? -1F : 1F);
        pose.translate(-centre / 16F, 2F / 16F, 0F);

        ResourceLocation skin = player.getSkinTextureLocation();
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(skin));
        for (ModelPart part : new ModelPart[]{arm, sleeve}) {
            PartPose saved = part.storePose();
            boolean visible = part.visible;
            part.loadPose(PartPose.ZERO);
            part.visible = true;
            part.render(pose, out, light, OverlayTexture.NO_OVERLAY);
            part.loadPose(saved);
            part.visible = visible;
        }
        pose.popPose();
    }
}
