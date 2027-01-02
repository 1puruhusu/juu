package com.puruhusu.juu.tank;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;

/** 戦車の砲弾。命中の判定はサーバーだけで行う。 */
public class TankShell extends Projectile implements IEntityAdditionalSpawnData {
    private static final double GRAVITY = 0.025;

    private ShellType type = ShellType.AP;
    private Entity vehicle;
    private double travelled;

    public TankShell(EntityType<? extends TankShell> entity, Level level) {
        super(entity, level);
        noCulling = true;
    }

    public TankShell(Level level, LivingEntity gunner, TankEntity vehicle, ShellType type) {
        this(TankRegistry.SHELL.get(), level);
        setOwner(gunner);
        this.vehicle = vehicle;
        this.type = type;
    }

    public void launch(Vec3 from, Vec3 dir) {
        setPos(from.x, from.y, from.z);
        setDeltaMovement(dir.scale(type.speed));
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
        if (tickCount > 100 || !level().isLoaded(net.minecraft.core.BlockPos.containing(end))) {
            if (!level().isClientSide) discard();
            return;
        }
        if (level() instanceof ServerLevel server && hit(server, start, end)) {
            discard();
            return;
        }
        if (level().isClientSide) {
            level().addParticle(type == ShellType.HE ? ParticleTypes.SMOKE : ParticleTypes.FLAME,
                    start.x, start.y, start.z, 0, 0, 0);
        }
        travelled += motion.length();
        setPos(end.x, end.y, end.z);
        setDeltaMovement(motion.add(0, -GRAVITY, 0));
    }

    /** この tick で何かに当たったら処理して true。 */
    private boolean hit(ServerLevel level, Vec3 start, Vec3 end) {
        HitResult block = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        double length = stop.distanceTo(start);

        TankEntity tank = null;
        TankArmor.Hit armor = null, track = null;
        double nearest = Double.MAX_VALUE;
        AABB area = new AABB(start, stop).inflate(3.5);
        for (TankEntity other : level.getEntitiesOfClass(TankEntity.class, area, t -> t != vehicle)) {
            Vec3 a = other.toLocal(start), b = other.toLocal(stop);
            TankArmor.Hit h = TankArmor.armor(a, b, other.turret);
            TankArmor.Hit t = TankArmor.track(a, b);
            if (h == null && t == null) continue;
            double first = Math.min(h == null ? 1 : h.t(), t == null ? 1 : t.t()) * length;
            if (first < nearest) {
                nearest = first;
                tank = other;
                armor = h;
                track = t;
            }
        }
        Entity living = null;
        for (Entity e : level.getEntities(this, area, e -> e instanceof LivingEntity && e.isAlive()
                && e != getOwner() && !(e.getVehicle() instanceof TankEntity))) {
            var point = e.getBoundingBox().inflate(0.15).clip(start, stop);
            if (point.isPresent() && point.get().distanceTo(start) < nearest) {
                nearest = point.get().distanceTo(start);
                living = e;
            }
        }

        if (living != null) {
            living.hurt(damageSources().thrown(this, getOwner()), type.damage);
            if (type == ShellType.HE) explode(level, living.position().add(0, 0.5, 0));
            return true;
        }
        if (tank != null) {
            Vec3 dir = end.subtract(start).normalize();
            boolean through = track != null && (armor == null || track.t() <= armor.t());
            if (through) tank.breakTrack(track.part(), getOwner());
            if (armor != null) tank.onShell(type, armor, through, dir, travelled + armor.t() * length, getOwner());
            if (type == ShellType.HE) explode(level, start.lerp(stop, Math.max(0, nearest / Math.max(length, 1.0E-6))));
            return true;
        }
        if (block.getType() != HitResult.Type.MISS) {
            Vec3 at = block.getLocation();
            if (type == ShellType.HE) {
                explode(level, at.subtract(end.subtract(start).normalize().scale(0.3)));
            } else {
                level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 20, 0.4, 0.4, 0.4, 0.05);
                level.playSound(null, at.x, at.y, at.z, TankRegistry.IMPACT.get(),
                        net.minecraft.sounds.SoundSource.BLOCKS, 4F, 1F);
            }
            return true;
        }
        return false;
    }

    /** 榴弾の爆発。地形は壊さない。 */
    private void explode(ServerLevel level, Vec3 at) {
        level.explode(this, at.x, at.y, at.z, 3.5F, Level.ExplosionInteraction.NONE);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buf) {
        Vec3 v = getDeltaMovement();
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
        buf.writeByte(type.ordinal());
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buf) {
        setDeltaMovement(buf.readDouble(), buf.readDouble(), buf.readDouble());
        type = ShellType.of(buf.readByte());
    }
}
