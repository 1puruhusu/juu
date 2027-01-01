package com.puruhusu.juu.gear;

import com.puruhusu.juu.Juu;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 軍用装備の登録。 */
public final class Gear {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Juu.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Juu.MODID);
    private static final List<RegistryObject<Item>> ALL = new ArrayList<>();

    public static final RegistryObject<Item> HELMET = add("helmet", () -> new GearArmor(ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> VEST = add("plate_vest", () -> new GearArmor(ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> PANTS = add("combat_pants", () -> new GearArmor(ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> BOOTS = add("combat_boots", () -> new GearArmor(ArmorItem.Type.BOOTS));
    public static final RegistryObject<Item> BACKPACK = add("backpack", () -> new BackpackItem(one()));
    public static final RegistryObject<Item> NVG = add("night_vision", () -> new Item(one()));
    public static final RegistryObject<Item> BINOCULARS = add("binoculars", () -> new FieldItems.Binoculars(one()));
    public static final RegistryObject<Item> GPS = add("gps", () -> new FieldItems.Gps(one()));
    public static final RegistryObject<Item> RATION = add("ration", () -> new Item(new Item.Properties().stacksTo(16)
            .food(new FoodProperties.Builder().nutrition(10).saturationMod(0.8F).build())));
    public static final RegistryObject<Item> CANTEEN = add("canteen",
            () -> new FieldItems.Canteen(new Item.Properties().durability(6)));
    public static final RegistryObject<Item> FIRST_AID = add("first_aid_kit",
            () -> new FieldItems.FirstAid(new Item.Properties().durability(3)));
    public static final RegistryObject<Item> SLEEPING_BAG = add("sleeping_bag", () -> new FieldItems.SleepingBag(one()));
    public static final RegistryObject<Item> E_TOOL = add("entrenching_tool",
            () -> new ShovelItem(Tiers.IRON, 2.5F, -2.8F, new Item.Properties()));

    static {
        TABS.register("gear", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.juu.gear"))
                .icon(() -> new ItemStack(HELMET.get()))
                .displayItems((params, output) -> ALL.forEach(i -> output.accept(i.get())))
                .build());
    }

    private static RegistryObject<Item> add(String name, Supplier<Item> item) {
        RegistryObject<Item> object = ITEMS.register(name, item);
        ALL.add(object);
        return object;
    }

    private static Item.Properties one() {
        return new Item.Properties().stacksTo(1);
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        TABS.register(bus);
    }

    enum Material implements ArmorMaterial {
        TACTICAL;

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return switch (type) {
                case HELMET -> 363;
                case CHESTPLATE -> 528;
                case LEGGINGS -> 495;
                case BOOTS -> 429;
            };
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return switch (type) {
                case HELMET -> 3;
                case CHESTPLATE -> 8;
                case LEGGINGS -> 4;
                case BOOTS -> 2;
            };
        }

        @Override
        public int getEnchantmentValue() {
            return 10;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_LEATHER;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(Items.IRON_INGOT);
        }

        @Override
        public String getName() {
            return "juu:tactical";
        }

        @Override
        public float getToughness() {
            return 2.0F;
        }

        @Override
        public float getKnockbackResistance() {
            return 0.0F;
        }
    }

    private Gear() {
    }
}
