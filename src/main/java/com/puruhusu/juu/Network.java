package com.puruhusu.juu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** クライアントからサーバーへの操作通知。 */
public final class Network {
    private static final String VERSION = "6";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Juu.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public record Fire(float yaw, float pitch, boolean aiming) {
        static void encode(Fire m, FriendlyByteBuf b) {
            b.writeFloat(m.yaw);
            b.writeFloat(m.pitch);
            b.writeBoolean(m.aiming);
        }

        static Fire decode(FriendlyByteBuf b) {
            return new Fire(b.readFloat(), b.readFloat(), b.readBoolean());
        }
    }

    public record Action(boolean reload) {
        static void encode(Action m, FriendlyByteBuf b) {
            b.writeBoolean(m.reload);
        }

        static Action decode(FriendlyByteBuf b) {
            return new Action(b.readBoolean());
        }
    }

    public record HitMark(int type) {
        public static final int BODY = 0, HEAD = 1, KILL = 2;

        static void encode(HitMark m, FriendlyByteBuf b) {
            b.writeByte(m.type);
        }

        static HitMark decode(FriendlyByteBuf b) {
            return new HitMark(b.readByte());
        }
    }

    /** 着弾の見た目。kind: 0=ブロック 1=生き物 2=水面 */
    public record Impact(int kind, Vec3 pos, Vec3 dir, Direction face, BlockPos block) {
        static void encode(Impact m, FriendlyByteBuf b) {
            b.writeByte(m.kind);
            b.writeDouble(m.pos.x);
            b.writeDouble(m.pos.y);
            b.writeDouble(m.pos.z);
            b.writeFloat((float) m.dir.x);
            b.writeFloat((float) m.dir.y);
            b.writeFloat((float) m.dir.z);
            b.writeEnum(m.face);
            b.writeBlockPos(m.block);
        }

        static Impact decode(FriendlyByteBuf b) {
            return new Impact(b.readByte(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                    new Vec3(b.readFloat(), b.readFloat(), b.readFloat()), b.readEnum(Direction.class), b.readBlockPos());
        }
    }

    /** パルクール動作の通知（値は Parkour の定数）。 */
    public record Move(int action) {
        static void encode(Move m, FriendlyByteBuf b) {
            b.writeByte(m.action);
        }

        static Move decode(FriendlyByteBuf b) {
            return new Move(b.readByte());
        }
    }

    /** 戦車の操作。AIM は砲塔の角度と俯仰、SHELL は turret に弾の番号を入れる。 */
    public record Tank(int action, float turret, float pitch) {
        public static final int AIM = 0, FIRE = 1, SHELL = 2, REPAIR = 3, DISMOUNT = 4;

        static void encode(Tank m, FriendlyByteBuf b) {
            b.writeByte(m.action);
            b.writeFloat(m.turret);
            b.writeFloat(m.pitch);
        }

        static Tank decode(FriendlyByteBuf b) {
            return new Tank(b.readByte(), b.readFloat(), b.readFloat());
        }
    }

    private static void tank(ServerPlayer player, Tank m) {
        if (!(player.getVehicle() instanceof com.puruhusu.juu.tank.TankEntity tank)
                || tank.getControllingPassenger() != player) return;
        switch (m.action()) {
            case Tank.AIM -> tank.aim(m.turret(), m.pitch());
            case Tank.FIRE -> tank.fire(player);
            case Tank.SHELL -> tank.selectShell((int) m.turret());
            case Tank.REPAIR -> tank.setRepairing(true);
            case Tank.DISMOUNT -> player.stopRiding();
            default -> {
            }
        }
    }

    static void register() {
        CHANNEL.registerMessage(5, Tank.class, Tank::encode, Tank::decode,
                (m, ctx) -> handle(ctx, p -> tank(p, m)),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(4, Move.class, Move::encode, Move::decode,
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        if (ctx.get().getSender() != null) Parkour.handle(ctx.get().getSender(), m.action());
                    });
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(3, Impact.class, Impact::encode, Impact::decode,
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            com.puruhusu.juu.client.Fx.impact(m.kind(), m.pos(), m.dir(), m.face(), m.block())));
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2, HitMark.class, HitMark::encode, HitMark::decode,
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> com.puruhusu.juu.client.Feedback.onHit(m.type())));
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(0, Fire.class, Fire::encode, Fire::decode,
                (m, ctx) -> handle(ctx, p -> GunItem.tryFire(p, m.yaw(), m.pitch(), m.aiming())),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Action.class, Action::encode, Action::decode,
                (m, ctx) -> handle(ctx, p -> {
                    if (m.reload()) GunItem.startReload(p);
                    else GunItem.toggleMode(p);
                }),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static void handle(Supplier<NetworkEvent.Context> ctx, Consumer<ServerPlayer> action) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> {
            ServerPlayer player = c.getSender();
            if (player != null) action.accept(player);
        });
        c.setPacketHandled(true);
    }
}
