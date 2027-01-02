package com.puruhusu.juu;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

@Mod(Juu.MODID)
public class Juu {
    public static final String MODID = "juu";

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);

    public static final RegistryObject<SoundEvent> SHOT = sound("rifle_shot");
    public static final RegistryObject<SoundEvent> DRY = sound("rifle_dry");
    public static final RegistryObject<SoundEvent> MODE = sound("rifle_mode");
    public static final RegistryObject<SoundEvent> MAG_OUT = sound("rifle_mag_out");
    public static final RegistryObject<SoundEvent> MAG_IN = sound("rifle_mag_in");
    public static final RegistryObject<SoundEvent> BOLT = sound("rifle_bolt");
    public static final RegistryObject<SoundEvent> HIT = sound("hit");
    public static final RegistryObject<SoundEvent> HEADSHOT = sound("headshot");
    public static final RegistryObject<SoundEvent> KILL = sound("kill");

    public static final RegistryObject<SoundEvent> CASING = sound("casing");

    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MODID);
    public static final RegistryObject<SimpleParticleType> FX_SMOKE = particle("smoke");
    public static final RegistryObject<SimpleParticleType> FX_SPARK = particle("spark");
    public static final RegistryObject<SimpleParticleType> FX_CASING = particle("casing");
    public static final RegistryObject<SimpleParticleType> FX_HOLE = particle("hole");

    private static RegistryObject<SimpleParticleType> particle(String name) {
        return PARTICLES.register(name, () -> new SimpleParticleType(true));
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MODID, name)));
    }

    public static final RegistryObject<Item> ROUND = item("rifle_round");
    public static final RegistryObject<Item> PISTOL_ROUND = item("pistol_round");
    public static final RegistryObject<Item> SNIPER_ROUND = item("sniper_round");
    public static final RegistryObject<Item> SHELL = item("shotgun_shell");

    public static final RegistryObject<Item> RIFLE = gun(GunType.RIFLE, ROUND);
    public static final RegistryObject<Item> SMG = gun(GunType.SMG, PISTOL_ROUND);
    public static final RegistryObject<Item> SNIPER = gun(GunType.SNIPER, SNIPER_ROUND);
    public static final RegistryObject<Item> SHOTGUN = gun(GunType.SHOTGUN, SHELL);
    public static final List<RegistryObject<Item>> GUNS = List.of(RIFLE, SMG, SNIPER, SHOTGUN);

    private static final RegistryObject<SoundEvent> SMG_SHOT = sound("smg_shot");
    private static final RegistryObject<SoundEvent> SNIPER_SHOT = sound("sniper_shot");
    private static final RegistryObject<SoundEvent> SHOTGUN_SHOT = sound("shotgun_shot");

    public static SoundEvent shot(GunType type) {
        return switch (type) {
            case RIFLE -> SHOT.get();
            case SMG -> SMG_SHOT.get();
            case SNIPER -> SNIPER_SHOT.get();
            case SHOTGUN -> SHOTGUN_SHOT.get();
        };
    }

    private static RegistryObject<Item> item(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()));
    }

    private static RegistryObject<Item> gun(GunType type, RegistryObject<Item> round) {
        return ITEMS.register(type.id, () -> new GunItem(type, round, new Item.Properties().stacksTo(1)));
    }

    public static final RegistryObject<EntityType<BulletEntity>> BULLET =
            ENTITIES.register("bullet", () -> EntityType.Builder
                    .<BulletEntity>of(BulletEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .setShouldReceiveVelocityUpdates(false)
                    .build("bullet"));

    public static final RegistryObject<CreativeModeTab> TAB =
            TABS.register("weapons", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.juu"))
                    .icon(() -> new ItemStack(RIFLE.get()))
                    .displayItems((params, output) -> {
                        for (RegistryObject<Item> gun : GUNS) output.accept(gun.get());
                        for (RegistryObject<Item> r : List.of(ROUND, PISTOL_ROUND, SNIPER_ROUND, SHELL)) output.accept(r.get());
                        output.accept(com.puruhusu.juu.tank.TankRegistry.TANK_ITEM.get());
                        for (var type : com.puruhusu.juu.tank.ShellType.values()) {
                            output.accept(com.puruhusu.juu.tank.TankRegistry.shellItem(type));
                        }
                    })
                    .build());

    public Juu() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
        SOUNDS.register(bus);
        PARTICLES.register(bus);
        com.puruhusu.juu.gear.Gear.register(bus);
        com.puruhusu.juu.tank.TankRegistry.register(bus);
        Network.register();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, NoInvulnerability.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }
}
