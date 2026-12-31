package com.puruhusu.juu;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** 小銃。弾数・射撃モード・装填状態は ItemStack の NBT に持つ。 */
public class RifleItem extends Item {
    public static final int MAGAZINE = 30;
    public static final int FIRE_INTERVAL = 2;   // tick (600発/分)
    public static final int RELOAD_TICKS = 40;
    private static final float HIP_SPREAD = 1.0F;    // 度（覗き込まずに撃つとき）
    private static final float AIM_SPREAD = 0.25F;
    private static final float MOVE_SPREAD = 1.5F;

    private static final String AMMO = "Ammo";
    private static final String RELOAD = "Reload";
    private static final String SEMI = "Semi";

    /** サーバー側の連射速度制限。 */
    private static final Map<Player, Long> NEXT_SHOT = new WeakHashMap<>();

    public RifleItem(Properties properties) {
        super(properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return com.puruhusu.juu.client.RiflePose.POSE;
            }
        });
    }

    public static int ammo(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getInt(AMMO);
    }

    public static int reloadTicks(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getInt(RELOAD);
    }

    public static boolean isSemi(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(SEMI);
    }

    public static int reserve(Player player) {
        Inventory inv = player.getInventory();
        int count = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Juu.ROUND.get())) count += s.getCount();
        }
        return count;
    }

    public static void tryFire(ServerPlayer player, float yaw, float pitch, boolean aiming) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof RifleItem) || player.isSpectator() || !player.isAlive()) return;
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
        if (reloadTicks(stack) > 0 || ammo(stack) <= 0) return;

        ServerLevel level = player.serverLevel();
        // 通信の揺らぎで 1〜2 発まとめて届いても落とさないようにする
        long now = level.getGameTime();
        long next = Math.max(NEXT_SHOT.getOrDefault(player, 0L), now - FIRE_INTERVAL);
        if (next > now + FIRE_INTERVAL) return;
        NEXT_SHOT.put(player, next + FIRE_INTERVAL);

        if (!player.getAbilities().instabuild) {
            stack.getOrCreateTag().putInt(AMMO, ammo(stack) - 1);
        }

        float spread = aiming ? AIM_SPREAD : HIP_SPREAD;
        if (player.isSprinting() || !player.onGround()) spread += MOVE_SPREAD;
        float clampedPitch = Math.max(-90F, Math.min(90F, pitch));

        BulletEntity bullet = new BulletEntity(level, player);
        bullet.launch(clampedPitch, yaw, spread);
        level.addFreshEntity(bullet);

        level.playSound(player, player.getX(), player.getEyeY(), player.getZ(),
                Juu.SHOT.get(), SoundSource.PLAYERS, 6.0F, 0.96F + level.random.nextFloat() * 0.08F);
        Vec3 muzzle = player.getEyePosition().add(player.getViewVector(1F).scale(1.2)).add(0, -0.15, 0);
        for (ServerPlayer other : level.players()) {
            if (other != player) {
                level.sendParticles(other, ParticleTypes.SMOKE, false,
                        muzzle.x, muzzle.y, muzzle.z, 2, 0.02, 0.02, 0.02, 0.01);
            }
        }
    }

    public static void startReload(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof RifleItem) || player.isSpectator()) return;
        if (reloadTicks(stack) > 0 || ammo(stack) >= MAGAZINE) return;
        if (!player.getAbilities().instabuild && reserve(player) == 0) return;
        stack.getOrCreateTag().putInt(RELOAD, RELOAD_TICKS);
        play(player, Juu.MAG_OUT.get());
    }

    public static void toggleMode(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof RifleItem)) return;
        stack.getOrCreateTag().putBoolean(SEMI, !isSemi(stack));
        play(player, Juu.MODE.get());
    }

    private static void play(ServerPlayer player, SoundEvent sound) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer player)) return;
        int left = reloadTicks(stack);
        if (left <= 0) return;
        if (player.getMainHandItem() != stack) {      // 持ち替えたら装填中止
            stack.getOrCreateTag().putInt(RELOAD, 0);
            return;
        }
        stack.getOrCreateTag().putInt(RELOAD, left - 1);
        if (left == 18) play(player, Juu.MAG_IN.get());
        if (left == 7) play(player, Juu.BOLT.get());
        if (left == 1) finishReload(stack, player);
    }

    private static void finishReload(ItemStack stack, ServerPlayer player) {
        int need = MAGAZINE - ammo(stack);
        if (!player.getAbilities().instabuild) {
            Inventory inv = player.getInventory();
            int taken = 0;
            for (int i = 0; i < inv.getContainerSize() && taken < need; i++) {
                ItemStack s = inv.getItem(i);
                if (!s.is(Juu.ROUND.get())) continue;
                int n = Math.min(need - taken, s.getCount());
                s.shrink(n);
                taken += n;
            }
            need = taken;
        }
        stack.getOrCreateTag().putInt(AMMO, ammo(stack) + need);
    }

    /** NBT が変わるたびに持ち替えアニメーションが出るのを防ぐ。 */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }
}
