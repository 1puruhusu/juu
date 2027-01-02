package com.puruhusu.juu;

import net.minecraftforge.common.ForgeConfigSpec;

/** クライアントの設定（config/juu-client.toml）。 */
public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue CAMERA_MOTION;
    public static final ForgeConfigSpec.DoubleValue CAMERA_STRENGTH;
    public static final ForgeConfigSpec.BooleanValue EFFECTS;
    public static final ForgeConfigSpec.BooleanValue PARKOUR;
    public static final ForgeConfigSpec.BooleanValue GPU_CACHE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        CAMERA_MOTION = b.comment("移動や振り向きに合わせてカメラを傾ける").define("cameraMotion", true);
        CAMERA_STRENGTH = b.comment("カメラ演出の強さ").defineInRange("cameraStrength", 1.0, 0.0, 2.0);
        EFFECTS = b.comment("薬莢・煙・着弾・弾痕などの映像効果").define("effects", true);
        PARKOUR = b.comment("緊急回避・よじ登り・壁蹴り").define("parkour", true);
        GPU_CACHE = b.comment("銃の形を GPU に置いて使い回す（軽くする）").define("gpuGunCache", true);
        SPEC = b.build();
    }
}
