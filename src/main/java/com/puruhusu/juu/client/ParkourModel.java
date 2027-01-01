package com.puruhusu.juu.client;

import com.puruhusu.juu.GunItem;
import com.puruhusu.juu.Juu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/** パルクール中の手足の形を付けたプレイヤーモデル。 */
public final class ParkourModel extends PlayerModel<AbstractClientPlayer> {
    private ParkourModel(ModelPart root, boolean slim) {
        super(root, slim);
    }

    @Override
    public void setupAnim(AbstractClientPlayer player, float swing, float amount, float age, float headYaw,
                          float headPitch) {
        super.setupAnim(player, swing, amount, age, headYaw, headPitch);
        ParkourAnim.Kind kind = ParkourAnim.kind();
        if (kind == ParkourAnim.Kind.NONE || player != Minecraft.getInstance().player) return;
        float partial = Minecraft.getInstance().getFrameTime();
        float w = ParkourAnim.weight(partial);
        boolean gun = player.getMainHandItem().getItem() instanceof GunItem;   // 銃の構えは崩さない
        switch (kind) {
            case DODGE -> {
                pose(rightLeg, -0.5F, 0.35F, w);
                pose(leftLeg, 0.6F, -0.35F, w);
                if (!gun) {
                    pose(rightArm, 0.5F, 1.1F, w);
                    pose(leftArm, 0.5F, -1.1F, w);
                }
            }
            case CLIMB -> {
                // 前半は頭上の縁へ手を伸ばし、後半は押し下げて体を上げる
                float push = Mth.clamp((ParkourAnim.progress(partial) - 0.4F) / 0.35F, 0F, 1F);
                float arms = Mth.lerp(push, -2.9F, -0.4F);
                pose(rightArm, arms, 0.15F, w);
                pose(leftArm, arms, -0.15F, w);
                pose(rightLeg, Mth.lerp(push, 0.2F, -1.5F), 0F, w);
                pose(leftLeg, Mth.lerp(push, -0.6F, 0.5F), 0F, w);
            }
            case KICK -> {
                pose(rightLeg, 1.1F, 0.1F, w);
                pose(leftLeg, -1.3F, -0.1F, w);
                if (!gun) {
                    pose(rightArm, -1.9F, 0.7F, w);
                    pose(leftArm, 0.7F, -0.9F, w);
                }
            }
            default -> {
            }
        }
        hat.copyFrom(head);
        rightPants.copyFrom(rightLeg);
        leftPants.copyFrom(leftLeg);
        rightSleeve.copyFrom(rightArm);
        leftSleeve.copyFrom(leftArm);
    }

    private static void pose(ModelPart part, float x, float z, float w) {
        part.xRot = Mth.lerp(w, part.xRot, x);
        part.zRot = Mth.lerp(w, part.zRot, z);
    }

    @Mod.EventBusSubscriber(modid = Juu.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Install {
        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (!(event.getSkin(skin) instanceof PlayerRenderer renderer)) continue;
                boolean slim = "slim".equals(skin);
                ModelPart root = event.getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER);
                // f_115290_ = LivingEntityRenderer.model
                ObfuscationReflectionHelper.setPrivateValue(LivingEntityRenderer.class, renderer,
                        new ParkourModel(root, slim), "f_115290_");
            }
        }
    }
}
