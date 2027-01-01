package com.puruhusu.juu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/** パルクールのサーバー側: 姿勢と落下ダメージ。移動そのものはクライアントで行う。 */
@Mod.EventBusSubscriber(modid = Juu.MODID)
public final class Parkour {
    public static final int SLIDE_START = 0, SLIDE_END = 1, ROLL = 2, GRAB = 3;
    private static final Map<Player, Long> ROLLED = new WeakHashMap<>();

    static void handle(ServerPlayer player, int action) {
        switch (action) {
            case SLIDE_START -> player.setForcedPose(Pose.SWIMMING);
            case SLIDE_END -> player.setForcedPose(null);
            case ROLL -> ROLLED.put(player, player.level().getGameTime());
            case GRAB -> player.resetFallDistance();   // 壁蹴り・壁走り・よじ登りで落下が仕切り直し
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Long at = ROLLED.remove(player);
        if (at != null && player.level().getGameTime() - at <= 20) {
            event.setDistance(Math.max(0F, event.getDistance() - 5F));
            event.setDamageMultiplier(event.getDamageMultiplier() * 0.5F);
        }
    }

    private Parkour() {
    }
}
