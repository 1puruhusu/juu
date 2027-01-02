package com.puruhusu.juu.tank;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** 1人で操縦と射撃をする戦車。走行は操縦者のクライアントが計算する（ボートと同じ方式）。 */
public class TankEntity extends Entity {
    public static final int TRACK_LEFT = 1, TRACK_RIGHT = 2, ENGINE = 4, RING = 8, BREECH = 16;
    public static final float MAX_HP = 100F;
    public static final int RELOAD_TICKS = 80, REPAIR_TICKS = 100;

    private static final EntityDataAccessor<Float> HP = data(EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TURRET = data(EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> PITCH = data(EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> BROKEN = data(EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RELOAD = data(EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SHELL = data(EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> REPAIR = data(EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> NEXT = data(EntityDataSerializers.INT);

    private static <T> EntityDataAccessor<T> data(net.minecraft.network.syncher.EntityDataSerializer<T> s) {
        return SynchedEntityData.defineId(TankEntity.class, s);
    }

    /** 直前の被弾の内容（テストと画面表示用）。 */
    public static String lastResult = "";

    /** 操縦入力（-1..1）。操縦者のクライアントが毎 tick 書き込む。 */
    public float inputForward, inputTurn;
    /** 走行速度（ブロック/tick）。 */
    public float speed;
    /** 描画用の砲塔の角度（車体に対して）と俯仰。 */
    public float turret, turretO, pitch, pitchO;
    private boolean repairing;
    private Vec3 lastPosition = Vec3.ZERO;
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ;
    private float lerpYaw;

    public TankEntity(EntityType<? extends TankEntity> type, Level level) {
        super(type, level);
        blocksBuilding = true;
        setMaxUpStep(1.1F);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(HP, MAX_HP);
        entityData.define(TURRET, 0F);
        entityData.define(PITCH, 0F);
        entityData.define(BROKEN, 0);
        entityData.define(RELOAD, 0);
        entityData.define(SHELL, 0);
        entityData.define(NEXT, 0);
        entityData.define(REPAIR, 0);
    }

    public float hp() {
        return entityData.get(HP);
    }

    public boolean destroyed() {
        return hp() <= 0F;
    }

    public boolean broken(int module) {
        return (entityData.get(BROKEN) & module) != 0;
    }

    public int reload() {
        return entityData.get(RELOAD);
    }

    public int reloadTime() {
        return broken(BREECH) ? RELOAD_TICKS * 2 : RELOAD_TICKS;
    }

    public ShellType shell() {
        return ShellType.of(entityData.get(SHELL));
    }

    /** 次に装填する弾。 */
    public ShellType nextShell() {
        return ShellType.of(entityData.get(NEXT));
    }

    public int repairProgress() {
        return entityData.get(REPAIR);
    }

    public float turretSpeed() {
        return broken(RING) ? 0.35F : 1.4F;
    }

    public boolean immobile() {
        return destroyed() || broken(TRACK_LEFT) || broken(TRACK_RIGHT);
    }

    // ---- 座標の変換 ----

    public Vec3 forward() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    private Vec3 right() {
        return Vec3.directionFromRotation(0, getYRot() + 90F);
    }

    /** 世界座標を、戦車から見た (右, 上, 前) にする。 */
    public Vec3 toLocal(Vec3 world) {
        Vec3 d = world.subtract(position());
        return new Vec3(d.dot(right()), d.y, d.dot(forward()));
    }

    public Vec3 toWorld(Vec3 local) {
        return position().add(right().scale(local.x)).add(forward().scale(local.z)).add(0, local.y, 0);
    }

    /** 砲の向き（世界座標）。 */
    public Vec3 gunDirection(float turretAngle, float gunPitch) {
        return Vec3.directionFromRotation(gunPitch, getYRot() + turretAngle);
    }

    /** 砲の俯仰軸の位置。 */
    public Vec3 trunnion(float turretAngle) {
        double rad = Math.toRadians(turretAngle);
        return toWorld(new Vec3(Math.sin(rad) * 0.8, 1.95, TankArmor.PIVOT + Math.cos(rad) * 0.8));
    }

    // ---- 毎 tick ----

    @Override
    public void tick() {
        super.tick();
        turretO = turret;
        pitchO = pitch;
        if (!level().isClientSide) {
            serverTick();
            turret = entityData.get(TURRET);
            pitch = entityData.get(PITCH);
        }
        if (isControlledByLocalInstance()) {   // 操縦者のクライアント、無人のときはサーバー
            lerpSteps = 0;
            drive();
        } else if (level().isClientSide) {
            if (lerpSteps > 0) {
                setPos(getX() + (lerpX - getX()) / lerpSteps, getY() + (lerpY - getY()) / lerpSteps,
                        getZ() + (lerpZ - getZ()) / lerpSteps);
                setYRot(getYRot() + Mth.wrapDegrees(lerpYaw - getYRot()) / lerpSteps);
                lerpSteps--;
            }
            turret = entityData.get(TURRET);
            pitch = entityData.get(PITCH);
        }
    }

    private void drive() {
        float max = broken(ENGINE) ? 0.12F : 0.34F;
        boolean crew = getControllingPassenger() != null;
        float forward = immobile() || !crew ? 0 : inputForward;
        float turn = immobile() || !crew ? 0 : inputTurn;
        float target = forward > 0 ? max * forward : 0.14F * forward;
        float accel = forward == 0 || Math.signum(target) != Math.signum(speed) ? 0.014F : broken(ENGINE) ? 0.003F : 0.006F;
        speed = immobile() ? 0 : Mth.approach(speed, target, accel);
        // 速いほど曲がりにくい。後退中はハンドルが逆になる
        float rate = turn * (2.2F - 1.0F * Math.abs(speed) / 0.34F) * (speed < -0.02F ? -1 : 1);
        setYRot(getYRot() + rate);
        double fall = onGround() ? -0.08 : Math.max(getDeltaMovement().y - 0.08, -1.5);
        Vec3 motion = forward().scale(speed).add(0, fall, 0);
        setDeltaMovement(motion);
        move(MoverType.SELF, motion);
        if (horizontalCollision) speed *= 0.5F;
    }

    private void serverTick() {
        int reload = reload();
        if (reload > 0) entityData.set(RELOAD, reload - 1);
        if (destroyed()) {
            if (tickCount % 3 == 0 && level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 1.8, getZ(), 2, 0.4, 0.1, 0.4, 0.01);
                server.sendParticles(ParticleTypes.FLAME, getX(), getY() + 1.7, getZ(), 4, 0.6, 0.1, 0.6, 0.01);
            }
            return;
        }
        if (broken(ENGINE) && tickCount % 5 == 0 && level() instanceof ServerLevel server) {
            Vec3 rear = toWorld(new Vec3(0, 1.7, -1.8));
            server.sendParticles(ParticleTypes.LARGE_SMOKE, rear.x, rear.y, rear.z, 2, 0.2, 0.1, 0.2, 0.01);
        }
        // 修理は停車中だけ進む
        boolean still = position().distanceToSqr(lastPosition) < 4.0E-4;
        lastPosition = position();
        if (repairing && getControllingPassenger() != null && (entityData.get(BROKEN) != 0 || hp() < MAX_HP)
                && still) {
            int progress = repairProgress() + 1;
            if (progress >= REPAIR_TICKS) {
                progress = 0;
                int bits = entityData.get(BROKEN);
                if (bits != 0) entityData.set(BROKEN, bits & (bits - 1));
                entityData.set(HP, Math.min(MAX_HP, hp() + 10F));
                playSound(TankRegistry.REPAIR.get(), 1F, 1F);
            }
            entityData.set(REPAIR, progress);
        } else {
            if (!still && repairProgress() > 0 || entityData.get(BROKEN) == 0 && hp() >= MAX_HP) repairing = false;
            if (repairProgress() != 0) entityData.set(REPAIR, 0);
        }
    }

    // ---- 操縦者からの操作（サーバー） ----

    public void aim(float turretAngle, float gunPitch) {
        if (destroyed() || !Float.isFinite(turretAngle) || !Float.isFinite(gunPitch)) return;
        entityData.set(TURRET, Mth.wrapDegrees(turretAngle));
        entityData.set(PITCH, Mth.clamp(gunPitch, -20F, 8F));
    }

    public void setRepairing(boolean value) {
        repairing = value;
    }

    /** War Thunder と同じく、選ぶと次弾になる。同じ弾をもう一度選ぶと、今すぐ装填し直す。 */
    public void selectShell(int index) {
        if (destroyed() || index < 0 || index >= ShellType.values().length) return;
        if (entityData.get(NEXT) != index) {
            entityData.set(NEXT, index);
        } else if (entityData.get(SHELL) != index) {
            entityData.set(SHELL, index);
            entityData.set(RELOAD, reloadTime());
            playSound(TankRegistry.BREECH.get(), 1F, 1F);
        }
    }

    public void fire(ServerPlayer gunner) {
        if (destroyed() || reload() > 0) return;
        ShellType type = shell();
        if (!gunner.getAbilities().instabuild && !take(gunner, TankRegistry.shellItem(type))) {
            gunner.displayClientMessage(net.minecraft.network.chat.Component.literal(type.label + " がありません"), true);
            return;
        }
        entityData.set(RELOAD, reloadTime());
        entityData.set(SHELL, entityData.get(NEXT));
        float t = entityData.get(TURRET), p = entityData.get(PITCH);
        Vec3 dir = gunDirection(t, p);
        Vec3 muzzle = trunnion(t).add(dir.scale(3.1));
        TankShell shell = new TankShell(level(), gunner, this, type);
        // 砲身の内側から飛ばし始め、目の前の壁もすり抜けないようにする
        shell.launch(trunnion(t).add(dir.scale(1.0)), dir);
        level().addFreshEntity(shell);
        ServerLevel server = (ServerLevel) level();
        server.playSound(null, muzzle.x, muzzle.y, muzzle.z, TankRegistry.CANNON.get(), SoundSource.PLAYERS, 12F,
                0.95F + random.nextFloat() * 0.1F);
        server.sendParticles(ParticleTypes.FLASH, muzzle.x, muzzle.y, muzzle.z, 1, 0, 0, 0, 0);
        for (int i = 0; i < 14; i++) {
            server.sendParticles(i < 6 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z,
                    0, dir.x + random.nextGaussian() * 0.25, dir.y + random.nextGaussian() * 0.25,
                    dir.z + random.nextGaussian() * 0.25, i < 6 ? 0.35 : 0.2);
        }
        server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 30, 1.8, 0.05, 2.0, 0.02);
    }

    private static boolean take(Player player, Item item) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(item)) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    // ---- 被弾 ----

    /** 砲弾を受ける。dir は弾の進む向き、distance は飛んだ距離。 */
    public void onShell(ShellType type, TankArmor.Hit hit, boolean throughTrack, Vec3 dir, double distance,
                        Entity attacker) {
        Vec3 local = new Vec3(dir.dot(right()), dir.y, dir.dot(forward())).normalize();
        Vec3 at = toWorld(hit.point());
        double penetration = type.penetration - type.falloff * distance - (throughTrack ? 20 : 0);
        double cos = Math.max(0.05, -local.dot(hit.normal()));
        double angle = Math.toDegrees(Math.acos(Math.min(1, cos)));
        double effective = hit.thickness() / cos;
        String name = (hit.part() == TankArmor.Part.TURRET ? "砲塔" : "車体")
                + switch (hit.face()) {
            case FRONT -> "前面";
            case SIDE -> "側面";
            case REAR -> "後面";
            case TOP -> "上面";
        };
        String result;
        ServerLevel server = (ServerLevel) level();
        if (type != ShellType.HE && angle > 70 && penetration < hit.thickness() * 3) {
            result = "跳弾";
            sound(TankRegistry.RICOCHET.get(), at);
            server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 24, 0.2, 0.2, 0.2, 0.6);
        } else if (penetration < effective) {
            result = "非貫通";
            sound(TankRegistry.CLANG.get(), at);
            server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 16, 0.2, 0.2, 0.2, 0.3);
            if (type == ShellType.HE) damage(3F);
        } else {
            result = "貫通";
            sound(TankRegistry.PENETRATE.get(), at);
            server.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 8, 0.1, 0.1, 0.1, 0);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 16, 0.3, 0.3, 0.3, 0.02);
            result += moduleDamage(hit);
            damage(type.damage);
        }
        lastResult = String.format("%s %s (%.0fmm / 貫通力%.0fmm)", name, result, Math.min(effective, 999), penetration);
        if (attacker instanceof ServerPlayer player) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(lastResult), true);
        }
    }

    /** 貫通した場所に応じて部位が壊れる。戻り値は表示用。 */
    private String moduleDamage(TankArmor.Hit hit) {
        float roll = random.nextFloat();
        if (hit.part() == TankArmor.Part.TURRET) {
            if (hit.face() == TankArmor.Face.FRONT) return roll < 0.6F ? broke(BREECH, "砲尾") : "";
            return roll < 0.6F ? broke(RING, "砲塔旋回装置") : "";
        }
        if (hit.face() == TankArmor.Face.REAR || hit.point().z < -1.0) return roll < 0.75F ? broke(ENGINE, "エンジン") : "";
        if (hit.face() == TankArmor.Face.SIDE && hit.point().z < 1.2 && roll < 0.25F) {
            damage(MAX_HP);
            return " 弾薬庫誘爆";
        }
        return "";
    }

    private String broke(int module, String name) {
        entityData.set(BROKEN, entityData.get(BROKEN) | module);
        return " " + name + "損傷";
    }

    public void breakTrack(TankArmor.Part part, Entity attacker) {
        String text = broke(part == TankArmor.Part.TRACK_LEFT ? TRACK_LEFT : TRACK_RIGHT, "履帯");
        lastResult = text.trim();
        sound(TankRegistry.CLANG.get(), position());
        if (attacker instanceof ServerPlayer player) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(lastResult), true);
        }
    }

    private void sound(net.minecraft.sounds.SoundEvent event, Vec3 at) {
        level().playSound(null, at.x, at.y, at.z, event, SoundSource.NEUTRAL, 4F, 0.9F + random.nextFloat() * 0.2F);
    }

    public void damage(float amount) {
        if (destroyed()) return;
        entityData.set(HP, Math.max(0F, hp() - amount));
        if (destroyed()) {
            ejectPassengers();
            level().explode(this, getX(), getY() + 2.0, getZ(), 2.5F, Level.ExplosionInteraction.NONE);
        }
    }

    // ---- 乗り降りと回収 ----

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (destroyed() || player.isSecondaryUseActive() || isVehicle()) return InteractionResult.PASS;
        if (!level().isClientSide) player.startRiding(this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** しゃがんで殴ると回収する。銃弾や爆風などは通さない。 */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !isRemoved() && source.getDirectEntity() instanceof Player player
                && player.isShiftKeyDown() && !isVehicle()) {
            if (!destroyed() && !player.getAbilities().instabuild) spawnAtLocation(TankRegistry.TANK_ITEM.get());
            discard();
            return true;
        }
        return false;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player player ? player : null;
    }

    @Override
    public double getPassengersRidingOffset() {
        return 1.2;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(3.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 192 * 192;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yRot;
        lerpSteps = Math.max(steps, 3);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(HP, tag.contains("HP") ? tag.getFloat("HP") : MAX_HP);
        entityData.set(TURRET, tag.getFloat("Turret"));
        entityData.set(PITCH, tag.getFloat("GunPitch"));
        entityData.set(BROKEN, tag.getInt("Broken"));
        entityData.set(SHELL, tag.getInt("Shell"));
        entityData.set(NEXT, tag.getInt("Shell"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("HP", hp());
        tag.putFloat("Turret", entityData.get(TURRET));
        tag.putFloat("GunPitch", entityData.get(PITCH));
        tag.putInt("Broken", entityData.get(BROKEN));
        tag.putInt("Shell", entityData.get(SHELL));
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
