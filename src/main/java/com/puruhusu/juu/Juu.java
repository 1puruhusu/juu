package com.puruhusu.juu;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(Juu.MODID)
public class Juu {
    public static final String MODID = "juu";

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<Item> RIFLE =
            ITEMS.register("rifle", () -> new RifleItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ROUND =
            ITEMS.register("rifle_round", () -> new Item(new Item.Properties()));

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
                        output.accept(RIFLE.get());
                        output.accept(ROUND.get());
                    })
                    .build());

    public Juu() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TABS.register(bus);
        Network.register();
    }
}
