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
import java.util.HashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 銃。弾数・射撃モード・装填状態は ItemStack の NBT に持つ。 */
public class GunItem extends Item {
    private static final float MOVE_SPREAD = 0.8F;
    /** 撃ち始めの、ブレない発数。 */
    private static final int STEADY_SHOTS = 3;
    /** 連射の続き具合。{最後に撃った時刻, 続けて撃った数}。撃つのをやめると戻る。 */
    private static final Map<Player, Map<Item, float[]>> HEAT = new WeakHashMap<>();
    /** テストで参照する、直前の射撃のブレ（度）。 */
    public static float lastSpread;

    private static final String AMMO = "Ammo";
    private static final String RELOAD = "Reload";
    private static final String SEMI = "Semi";

    /** サーバー側の連射速度制限。 */
    private static final Map<Player, Map<Item, Long>> NEXT_SHOT = new WeakHashMap<>();

    public final GunType type;
    private final Supplier<Item> round;

    public GunItem(GunType type, Supplier<Item> round, Properties properties) {
        super(properties);
        this.type = type;
        this.round = round;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.puruhusu.juu.client.GunMesh.instance();
            }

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

    public Item round() {
        return round.get();
    }

    /** 手に持っている銃の予備弾の数。 */
    public static int reserve(Player player) {
        if (!(player.getMainHandItem().getItem() instanceof GunItem gun)) return 0;
        Inventory inv = player.getInventory();
        int count = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(gun.round())) count += s.getCount();
        }
        return count;
    }

    public static void tryFire(ServerPlayer player, float yaw, float pitch, boolean aiming) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem gun) || player.isSpectator() || !player.isAlive()) return;
        GunType type = gun.type;
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
        if (reloadTicks(stack) > 0 && !type.shellByShell || ammo(stack) <= 0) return;

        ServerLevel level = player.serverLevel();
        // 通信の揺らぎで 1〜2 発まとめて届いても落とさないようにする
        long now = level.getGameTime();
        Map<Item, Long> times = NEXT_SHOT.computeIfAbsent(player, p -> new HashMap<>());
        long next = Math.max(times.getOrDefault(gun, 0L), now - type.interval);
        if (next > now + Math.min(type.interval, 2)) return;
        times.put(gun, next + type.interval);
        if (reloadTicks(stack) > 0) stack.getOrCreateTag().putInt(RELOAD, 0);   // 一発ずつの装填は撃つと中断

        if (!player.getAbilities().instabuild) {
            stack.getOrCreateTag().putInt(AMMO, ammo(stack) - 1);
        }

        float[] heat = HEAT.computeIfAbsent(player, p -> new java.util.HashMap<>())
                .computeIfAbsent(this, i -> new float[2]);
        float now = level.getGameTime();
        // 間隔より長く休んだ分だけ、1tick ごとに2発分戻る
        heat[1] = Math.max(0F, heat[1] - Math.max(0F, now - heat[0] - type.interval - 1) * 2F);
        float spread = Math.min(type.maxSpread, Math.max(0F, heat[1] - STEADY_SHOTS + 1) * type.bloom);
        if (aiming) spread *= 0.5F;
        heat[0] = now;
        heat[1] = Math.min(heat[1] + 1F, STEADY_SHOTS + (type.bloom > 0F ? type.maxSpread / type.bloom : 0F));
        if (player.isSprinting() || !player.onGround()) spread += MOVE_SPREAD;
        lastSpread = spread;
        float clampedPitch = Math.max(-90F, Math.min(90F, pitch));

        for (int i = 0; i < type.pellets; i++) {
            BulletEntity bullet = new BulletEntity(level, player);
            bullet.setType(type);
            bullet.launch(clampedPitch, yaw, spread + type.pelletSpread);
            level.addFreshEntity(bullet);
        }

        level.playSound(player, player.getX(), player.getEyeY(), player.getZ(),
                Juu.shot(type), SoundSource.PLAYERS, 6.0F, 0.96F + level.random.nextFloat() * 0.08F);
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
        if (!(stack.getItem() instanceof GunItem gun) || player.isSpectator()) return;
        if (reloadTicks(stack) > 0 || ammo(stack) >= gun.type.magazine) return;
        if (!player.getAbilities().instabuild && reserve(player) == 0) return;
        stack.getOrCreateTag().putInt(RELOAD, gun.type.reloadTicks);
        if (!gun.type.shellByShell) play(player, Juu.MAG_OUT.get());
    }

    public static void toggleMode(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem gun) || !gun.type.auto) return;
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
        if (type.shellByShell) {
            if (left == 5) play(player, Juu.MAG_IN.get());
            if (left == 1 && load(stack, player, 1) && ammo(stack) < type.magazine && (player.getAbilities().instabuild || reserve(player) > 0)) {
                stack.getOrCreateTag().putInt(RELOAD, type.reloadTicks);
            }
            return;
        }
        if (left == type.reloadTicks * 9 / 20) play(player, Juu.MAG_IN.get());
        if (left == type.reloadTicks * 7 / 40) play(player, Juu.BOLT.get());
        if (left == 1) load(stack, player, type.magazine - ammo(stack));
    }

    private boolean load(ItemStack stack, ServerPlayer player, int need) {
        if (!player.getAbilities().instabuild) {
            Inventory inv = player.getInventory();
            int taken = 0;
            for (int i = 0; i < inv.getContainerSize() && taken < need; i++) {
                ItemStack s = inv.getItem(i);
                if (!s.is(round())) continue;
                int n = Math.min(need - taken, s.getCount());
                s.shrink(n);
                taken += n;
            }
            need = taken;
        }
        stack.getOrCreateTag().putInt(AMMO, ammo(stack) + need);
        return need > 0;
    }

    /** NBT が変わるたびに持ち替えアニメーションが出るのを防ぐ。 */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }
}
