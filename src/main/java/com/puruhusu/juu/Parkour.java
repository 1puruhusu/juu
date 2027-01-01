package com.puruhusu.juu;

import net.minecraft.server.level.ServerPlayer;

/** パルクールのサーバー側。移動そのものはクライアントで行う。 */
public final class Parkour {
    public static final int GRAB = 0;

    static void handle(ServerPlayer player, int action) {
        if (action == GRAB) player.resetFallDistance();   // 壁蹴り・よじ登りで落下が仕切り直し
    }

    private Parkour() {
    }
}
