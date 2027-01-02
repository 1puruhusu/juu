package com.puruhusu.juu;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PacketDistributor;

/** 弾道を持つ弾丸。重力と空気抵抗を受ける。単位はブロック/tick。 */
public class BulletEntity extends Projectile implements IEntityAdditionalSpawnData {
    public static final double SPEED = 30.0;      // 600 ブロック/秒
    public static final double GRAVITY = 0.0245;  // 9.8 m/s^2
    public static final double DRAG = 0.99;
    private static final int LIFETIME = 40;
    private static final float HEADSHOT = 1.8F;

    /** クライアントの曳光表示用。 */
    public Vec3 spawnPos;
    public int ownerId = -1;
    public double tracerLimit = -1;
    private float baseDamage = 6.0F;
    private boolean falloff;

    public BulletEntity(EntityType<? extends BulletEntity> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    public BulletEntity(Level level, LivingEntity owner) {
        this(Juu.BULLET.get(), level);
        setOwner(owner);
        setPos(owner.getX(), owner.getEyeY() - 0.1, owner.getZ());
    }

    public void setType(GunType type) {
        baseDamage = type.damage;
        falloff = type.pellets > 1;   // 散弾は遠いほど弱くなる
    }

    public void launch(float pitch, float yaw, float spreadDegrees) {
        Vec3 dir = Vec3.directionFromRotation(pitch, yaw);
        double s = Math.tan(Math.toRadians(spreadDegrees)) * 0.5;
        dir = dir.add(random.nextGaussian() * s, random.nextGaussian() * s, random.nextGaussian() * s)
                .normalize();
        setDeltaMovement(dir.scale(SPEED));
    }

    /** 戦車の乗員は装甲の中なので当たらない。 */
    @Override
    protected boolean canHitEntity(Entity target) {
        return !(target.getVehicle() instanceof com.puruhusu.juu.tank.TankEntity) && super.canHitEntity(target);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 start = position();
        Vec3 motion = getDeltaMovement();
        Vec3 end = start.add(motion);

        if (tickCount > LIFETIME || !level().isLoaded(net.minecraft.core.BlockPos.containing(end))) {
            if (!level().isClientSide) discard();
            return;
        }

        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (!level().isClientSide && level().getFluidState(net.minecraft.core.BlockPos.containing(start)).isEmpty()) {
            // 水面に入ったら水しぶきを上げて、そこで止める
            BlockHitResult water = level().clip(new net.minecraft.world.level.ClipContext(start,
                    hit.getType() == HitResult.Type.MISS ? end : hit.getLocation(),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.ANY, this));
            if (water.getType() != HitResult.Type.MISS
                    && !level().getFluidState(water.getBlockPos()).isEmpty()) {
                effect(2, water.getLocation(), net.minecraft.core.Direction.UP, water.getBlockPos());
                discard();
                return;
            }
        }
        if (hit.getType() != HitResult.Type.MISS) {
            if (!level().isClientSide) {
                if (hit instanceof EntityHitResult e) {
                    damage(e.getEntity(), start, end);
                    Vec3 at = e.getEntity().getBoundingBox().inflate(0.05).clip(start, end).orElse(e.getLocation());
                    effect(1, at, net.minecraft.core.Direction.UP, e.getEntity().blockPosition());
                } else if (hit instanceof BlockHitResult b) {
                    effect(0, b.getLocation(), b.getDirection(), b.getBlockPos());
                }
            }
            discard();
            return;
        }

        setPos(end.x, end.y, end.z);
        setDeltaMovement(motion.scale(DRAG).add(0, -GRAVITY, 0));
    }

    private void damage(Entity target, Vec3 start, Vec3 end) {
        // 当たった高さで頭部かどうかを判定する
        double y = target.getBoundingBox().inflate(0.3).clip(start, end).map(v -> v.y).orElse(start.y);
        boolean head = target instanceof LivingEntity living
                && y >= living.getEyeY() - living.getBbHeight() * 0.12;
        DamageSource source = getOwner() instanceof LivingEntity owner
                ? damageSources().mobProjectile(this, owner)
                : damageSources().thrown(this, getOwner());
        float amount = falloff ? baseDamage * (1F - Math.min(0.6F, tickCount * 0.3F)) : baseDamage;
        target.invulnerableTime = 0;   // 連射でも全弾が有効になるように
        if (target.hurt(source, head ? amount * HEADSHOT : amount)
                && target instanceof LivingEntity living && getOwner() instanceof ServerPlayer shooter) {
            int type = living.isDeadOrDying() ? Network.HitMark.KILL
                    : head ? Network.HitMark.HEAD : Network.HitMark.BODY;
            Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> shooter), new Network.HitMark(type));
        }
    }

    /** 近くのプレイヤーに着弾の見た目を送る（描くのはクライアント）。 */
    private void effect(int kind, Vec3 p, net.minecraft.core.Direction face, net.minecraft.core.BlockPos block) {
        Vec3 dir = getDeltaMovement().normalize();
        Network.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                p.x, p.y, p.z, 128, level().dimension())), new Network.Impact(kind, p, dir, face, block));
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }

    /** クライアントは自前で弾道を計算するので、位置の補正は無視する。 */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    // 標準のスポーンパケットは速度が ±3.9 に切り詰められるため、別に送る
    @Override
    public void writeSpawnData(FriendlyByteBuf buf) {
        Vec3 v = getDeltaMovement();
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
        buf.writeVarInt(getOwner() == null ? -1 : getOwner().getId());
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buf) {
        setDeltaMovement(buf.readDouble(), buf.readDouble(), buf.readDouble());
        ownerId = buf.readVarInt();
        spawnPos = position();
    }
}
