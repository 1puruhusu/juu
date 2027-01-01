package com.puruhusu.juu.gear;

import com.puruhusu.juu.Juu;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 膝当てと戦闘靴は落下の衝撃を和らげる。 */
@Mod.EventBusSubscriber(modid = Juu.MODID)
public final class GearEvents {
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.getItemBySlot(EquipmentSlot.LEGS).is(Gear.PANTS.get())) {
            event.setDamageMultiplier(event.getDamageMultiplier() * 0.7F);
        }
        if (e.getItemBySlot(EquipmentSlot.FEET).is(Gear.BOOTS.get())) {
            event.setDistance(Math.max(0F, event.getDistance() - 2F));
        }
    }

    private GearEvents() {
    }
}
