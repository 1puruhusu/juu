package com.puruhusu.juu;

import net.minecraft.network.FriendlyByteBuf;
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
    private static final String VERSION = "2";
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

    static void register() {
        CHANNEL.registerMessage(2, HitMark.class, HitMark::encode, HitMark::decode,
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> com.puruhusu.juu.client.Feedback.onHit(m.type())));
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(0, Fire.class, Fire::encode, Fire::decode,
                (m, ctx) -> handle(ctx, p -> RifleItem.tryFire(p, m.yaw(), m.pitch(), m.aiming())),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Action.class, Action::encode, Action::decode,
                (m, ctx) -> handle(ctx, p -> {
                    if (m.reload()) RifleItem.startReload(p);
                    else RifleItem.toggleMode(p);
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
