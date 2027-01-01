package com.puruhusu.juu.gear;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 背嚢: 右クリックで 27 枠の持ち物を開く。 */
final class BackpackItem extends Item {
    BackpackItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bag = player.getItemInHand(hand);
        if (player instanceof ServerPlayer) {
            NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(bag.getOrCreateTag(), items);
            SimpleContainer box = new SimpleContainer(27);
            for (int i = 0; i < 27; i++) box.setItem(i, items.get(i));
            box.addListener(c -> {
                for (int i = 0; i < 27; i++) items.set(i, box.getItem(i));
                ContainerHelper.saveAllItems(bag.getOrCreateTag(), items, true);
            });
            player.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, inv, box, hand, bag),
                    bag.getHoverName()));
            player.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 1F, 0.8F);
        }
        return InteractionResultHolder.sidedSuccess(bag, level.isClientSide);
    }

    private static final class Menu extends ChestMenu {
        private final InteractionHand hand;
        private final ItemStack bag;

        Menu(int id, Inventory inventory, SimpleContainer box, InteractionHand hand, ItemStack bag) {
            super(MenuType.GENERIC_9x3, id, inventory, box, 3);
            this.hand = hand;
            this.bag = bag;
        }

        @Override
        public boolean stillValid(Player player) {
            return player.getItemInHand(hand) == bag;
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            // 背嚢そのものは動かせない（入れ子と複製を防ぐ）
            if (slot >= 0 && slot < slots.size() && slots.get(slot).getItem().getItem() instanceof BackpackItem) return;
            if (type == ClickType.SWAP && player.getInventory().getItem(button).getItem() instanceof BackpackItem) return;
            super.clicked(slot, button, type, player);
        }
    }
}
