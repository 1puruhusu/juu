package com.puruhusu.juu.gear;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/** 立体の形を持つ防具。 */
final class GearArmor extends ArmorItem {
    GearArmor(Type type) {
        super(Gear.Material.TACTICAL, type, new Properties());
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot,
                                                         HumanoidModel<?> original) {
                return com.puruhusu.juu.client.GearModels.get(entity, slot);
            }
        });
    }
}
