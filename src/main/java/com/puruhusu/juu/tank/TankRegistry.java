package com.puruhusu.juu.tank;

import com.puruhusu.juu.Juu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 戦車まわりの登録と、乗員の保護。 */
@Mod.EventBusSubscriber(modid = Juu.MODID)
public final class TankRegistry {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Juu.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Juu.MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Juu.MODID);

    public static final RegistryObject<Item> TANK_ITEM =
            ITEMS.register("tank", () -> new TankItem(new Item.Properties().stacksTo(1)));
    private static final RegistryObject<Item> AP = round(ShellType.AP);
    private static final RegistryObject<Item> HE = round(ShellType.HE);
    private static final RegistryObject<Item> APCR = round(ShellType.APCR);

    public static final RegistryObject<EntityType<TankEntity>> TANK = ENTITIES.register("tank", () -> EntityType.Builder
            .<TankEntity>of(TankEntity::new, MobCategory.MISC)
            .sized(3.0F, 2.4F).clientTrackingRange(12).updateInterval(2).fireImmune().build("tank"));
    public static final RegistryObject<EntityType<TankShell>> SHELL = ENTITIES.register("tank_shell",
            () -> EntityType.Builder.<TankShell>of(TankShell::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F).clientTrackingRange(12).updateInterval(20)
                    .setShouldReceiveVelocityUpdates(false).build("tank_shell"));

    public static final RegistryObject<SoundEvent> CANNON = sound("cannon");
    public static final RegistryObject<SoundEvent> ENGINE = sound("tank_engine");
    public static final RegistryObject<SoundEvent> BREECH = sound("tank_breech");
    public static final RegistryObject<SoundEvent> CLANG = sound("armor_clang");
    public static final RegistryObject<SoundEvent> RICOCHET = sound("armor_ricochet");
    public static final RegistryObject<SoundEvent> PENETRATE = sound("armor_penetrate");
    public static final RegistryObject<SoundEvent> IMPACT = sound("shell_impact");
    public static final RegistryObject<SoundEvent> REPAIR = sound("tank_repair");

    private static RegistryObject<Item> round(ShellType type) {
        return ITEMS.register(type.id, () -> new Item(new Item.Properties().stacksTo(16)));
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Juu.MODID, name)));
    }

    public static Item shellItem(ShellType type) {
        return switch (type) {
            case AP -> AP.get();
            case HE -> HE.get();
            case APCR -> APCR.get();
        };
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
    }

    /** 装甲の中にいる乗員は、奈落などを除いてダメージを受けない。 */
    @SubscribeEvent
    public static void protectCrew(LivingAttackEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.getVehicle() instanceof TankEntity tank && !tank.destroyed()
                && !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)
                && !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)
                && !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.STARVE)) {
            event.setCanceled(true);
        }
    }

    private TankRegistry() {
    }
}
