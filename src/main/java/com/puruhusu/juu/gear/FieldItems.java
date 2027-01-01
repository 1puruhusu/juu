package com.puruhusu.juu.gear;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** 野外で使う道具。 */
final class FieldItems {
    private static void damage(ItemStack stack, LivingEntity user) {
        if (user instanceof Player p && p.getAbilities().instabuild) return;
        stack.setDamageValue(stack.getDamageValue() + 1);
        if (stack.getDamageValue() >= stack.getMaxDamage()) stack.shrink(1);
    }

    static final class Binoculars extends Item {
        Binoculars(Properties p) {
            super(p);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return ItemUtils.startUsingInstantly(level, player, hand);
        }

        @Override
        public int getUseDuration(ItemStack stack) {
            return 72000;
        }
    }

    static final class Gps extends Item {
        Gps(Properties p) {
            super(p);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide) {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> com.puruhusu.juu.client.GearClient::mark);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    static final class Canteen extends Item {
        Canteen(Properties p) {
            super(p);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType() == HitResult.Type.BLOCK && stack.isDamaged()
                    && level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
                stack.setDamageValue(0);
                player.playSound(SoundEvents.BOTTLE_FILL, 1F, 1F);
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            // 最後の1目盛りは残して、空の水筒にする
            if (stack.getDamageValue() >= stack.getMaxDamage() - 1) return InteractionResultHolder.fail(stack);
            return ItemUtils.startUsingInstantly(level, player, hand);
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.DRINK;
        }

        @Override
        public int getUseDuration(ItemStack stack) {
            return 32;
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
            if (!level.isClientSide) {
                user.clearFire();
                user.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0));
                user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0));
                damage(stack, user);
            }
            return stack;
        }
    }

    static final class FirstAid extends Item {
        FirstAid(Properties p) {
            super(p);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return ItemUtils.startUsingInstantly(level, player, hand);
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.BOW;
        }

        @Override
        public int getUseDuration(ItemStack stack) {
            return 60;
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
            if (!level.isClientSide) {
                user.heal(12F);
                user.removeEffect(MobEffects.POISON);
                user.removeEffect(MobEffects.WITHER);
                damage(stack, user);
            }
            return stack;
        }
    }

    static final class SleepingBag extends Item {
        SleepingBag(Properties p) {
            super(p);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (level instanceof ServerLevel server && player instanceof ServerPlayer) {
                String problem = !level.dimensionType().bedWorks() ? "message.juu.sleep.here"
                        : level.isDay() && !level.isThundering() ? "message.juu.sleep.day"
                        : !player.onGround() ? "message.juu.sleep.ground"
                        : !level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(12, 6, 12)).isEmpty()
                        ? "message.juu.sleep.monsters" : null;
                if (problem == null) {
                    long day = server.getDayTime() / 24000L;
                    server.setDayTime((day + 1) * 24000L);
                    server.setWeatherParameters(12000, 0, false, false);
                    player.heal(8F);
                    problem = "message.juu.sleep.done";
                }
                player.displayClientMessage(Component.translatable(problem), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    private FieldItems() {
    }
}
