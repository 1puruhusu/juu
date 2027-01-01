package com.puruhusu.juu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

import java.util.EnumMap;
import java.util.Map;

/** 装備の立体（ヘルメット、プレートとポーチ、膝当て、靴）。 */
public final class GearModels {
    private static final Map<EquipmentSlot, HumanoidModel<LivingEntity>> CACHE = new EnumMap<>(EquipmentSlot.class);

    public static HumanoidModel<?> get(LivingEntity entity, EquipmentSlot slot) {
        HumanoidModel<LivingEntity> model = CACHE.computeIfAbsent(slot, GearModels::build);
        if (slot == EquipmentSlot.HEAD) {
            // 暗視装置は、使っている間だけ目の前に下ろして見せる
            ModelPart goggles = model.head.getChild("goggles");
            goggles.visible = entity == Minecraft.getInstance().player && GearClient.nightVision;
        }
        return model;
    }

    /** 箱を1つ。uv はどこを取っても迷彩になる。 */
    private static CubeListBuilder box(float x, float y, float z, float w, float h, float d, float grow) {
        return CubeListBuilder.create().texOffs(0, 0).addBox(x, y, z, w, h, d, new CubeDeformation(grow));
    }

    private static CubeListBuilder dark(float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(40, 20).addBox(x, y, z, w, h, d);
    }

    private static HumanoidModel<LivingEntity> build(EquipmentSlot slot) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0F);
        PartDefinition root = mesh.getRoot();
        PartDefinition head = part(root, "head", 0, 0);
        part(root, "hat", 0, 0);
        PartDefinition body = part(root, "body", 0, 0);
        PartDefinition rightArm = part(root, "right_arm", -5, 2);
        PartDefinition leftArm = part(root, "left_arm", 5, 2);
        PartDefinition rightLeg = part(root, "right_leg", -1.9F, 12);
        PartDefinition leftLeg = part(root, "left_leg", 1.9F, 12);
        PartDefinition goggles = null;
        switch (slot) {
            case HEAD -> {
                add(head, "dome", box(-4, -9, -4, 8, 3, 8, 0.9F));
                add(head, "back", box(-4, -6, 2, 8, 3, 2, 0.8F));
                add(head, "left", box(3, -6, -2, 1, 3, 4, 0.8F));
                add(head, "right", box(-4, -6, -2, 1, 3, 4, 0.8F));
                add(head, "brim", box(-4, -6.6F, -4.6F, 8, 1, 2, 0.5F));
                add(head, "strap_l", dark(4.1F, -4, -0.5F, 0.4F, 4, 1));
                add(head, "strap_r", dark(-4.5F, -4, -0.5F, 0.4F, 4, 1));
                add(head, "mount", dark(-1, -8, -5.4F, 2, 2, 1));
                goggles = head.addOrReplaceChild("goggles", dark(-0.5F, -7, -6, 1, 3, 1), PartPose.ZERO);
                add(goggles, "tube_l", dark(0.6F, -5, -7.6F, 2, 2, 3));
                add(goggles, "tube_r", dark(-2.6F, -5, -7.6F, 2, 2, 3));
            }
            case CHEST -> {
                add(body, "carrier", box(-4, 0.5F, -2, 8, 10, 4, 0.55F));
                add(body, "front_plate", box(-3.5F, 1.5F, -3.4F, 7, 7, 1, 0.1F));
                add(body, "back_plate", box(-3.5F, 1.5F, 2.4F, 7, 8, 1, 0.1F));
                for (int i = 0; i < 3; i++) {
                    add(body, "mag_pouch" + i, dark(-3.6F + i * 2.5F, 6.5F, -4.5F, 2.2F, 3.5F, 1.2F));
                }
                add(body, "radio", dark(2.2F, 1.2F, -4.2F, 1.6F, 3, 1));
                add(body, "antenna", dark(2.6F, -2.5F, -4, 0.4F, 4, 0.4F));
                add(body, "side_pouch", box(-5.6F, 6, -1.5F, 1, 4, 3, 0.1F));
                add(rightArm, "shoulder", box(-3, -2.4F, -2, 4, 3, 4, 0.5F));
                add(leftArm, "shoulder", box(-1, -2.4F, -2, 4, 3, 4, 0.5F));
            }
            case LEGS -> {
                add(body, "belt", dark(-4.4F, 10.2F, -2.4F, 8.8F, 1.6F, 4.8F));
                for (PartDefinition leg : new PartDefinition[]{rightLeg, leftLeg}) {
                    add(leg, "cloth", box(-2, 0, -2, 4, 11, 4, 0.3F));
                    add(leg, "knee", dark(-1.8F, 4.6F, -3.1F, 3.6F, 3, 1));
                }
                add(rightLeg, "pocket", box(-3.1F, 2, -1.5F, 1, 3.5F, 3, 0F));
                add(leftLeg, "pocket", box(2.1F, 2, -1.5F, 1, 3.5F, 3, 0F));
            }
            default -> {
                for (PartDefinition leg : new PartDefinition[]{rightLeg, leftLeg}) {
                    add(leg, "shaft", dark(-2.4F, 7.5F, -2.4F, 4.8F, 4.7F, 4.8F));
                    add(leg, "toe", dark(-2.3F, 10.3F, -3.4F, 4.6F, 2, 1.2F));
                }
            }
        }
        ModelPart baked = LayerDefinition.create(mesh, 64, 32).bakeRoot();
        return new HumanoidModel<>(baked);
    }

    /** 元の形を消して、関節だけ残す。 */
    private static PartDefinition part(PartDefinition root, String name, float x, float y) {
        return root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, y, 0));
    }

    private static void add(PartDefinition parent, String name, CubeListBuilder cubes) {
        parent.addOrReplaceChild(name, cubes, PartPose.ZERO);
    }

    private GearModels() {
    }
}
