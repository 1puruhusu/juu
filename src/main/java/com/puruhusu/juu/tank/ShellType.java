package com.puruhusu.juu.tank;

/** 砲弾。貫通力 (mm) は距離で落ちる。 */
public enum ShellType {
    //  id            名前         初速  貫通  減衰/ブロック  威力
    AP("shell_ap", "徹甲弾", 6.0F, 125F, 0.25F, 35F),
    HE("shell_he", "榴弾", 4.5F, 25F, 0.0F, 45F),
    APCR("shell_apcr", "硬芯徹甲弾", 8.0F, 185F, 0.65F, 25F);

    public final String id, label;
    public final float speed, penetration, falloff, damage;

    ShellType(String id, String label, float speed, float penetration, float falloff, float damage) {
        this.id = id;
        this.label = label;
        this.speed = speed;
        this.penetration = penetration;
        this.falloff = falloff;
        this.damage = damage;
    }

    public static ShellType of(int i) {
        return values()[Math.floorMod(i, values().length)];
    }
}
