package com.puruhusu.juu.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;

/** 3人称視点で、両手で視線の方向に小銃を構える姿勢。走行中は銃口を下げる。 */
public final class RiflePose {
    static void resetScale(PlayerModel<?> model) {
        model.leftArm.yScale = model.rightArm.yScale = 1F;
        model.leftSleeve.yScale = model.rightSleeve.yScale = 1F;
    }

    public static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("JUU_RIFLE", true,
            (model, entity, arm) -> {
                boolean right = arm == HumanoidArm.RIGHT;
                float side = right ? 1F : -1F;
                ModelPart main = right ? model.rightArm : model.leftArm;
                ModelPart support = right ? model.leftArm : model.rightArm;
                float pitch = entity.isSprinting() ? 0.75F : model.head.xRot;
                // 銃床を肩に当てるように利き腕を内側・手前に寄せ、支える腕は被筒まで伸ばす
                main.x = -4F * side;
                main.z = 2F;
                main.xRot = -(float) Math.PI / 2F + pitch;
                main.yRot = model.head.yRot;
                main.zRot = 0F;
                support.x = 4F * side;
                support.z = -3F;
                support.yScale = 1.35F;
                support.xRot = -(float) Math.PI / 2F + pitch + 0.08F;
                support.yRot = model.head.yRot + 0.55F * side;
                support.zRot = 0F;
            });
}
