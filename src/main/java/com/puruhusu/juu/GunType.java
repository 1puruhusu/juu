package com.puruhusu.juu;

/** 銃ごとの性能と、描画に使う位置（モデルの px）。 */
public enum GunType {
    //      id     装弾 間隔 装填 増加  上限  粒 粒散  威力  反動  連射   一発ずつ 倍率  照準高
    RIFLE("rifle",   30,  2, 40, 0.12F, 1.2F, 1, 0.0F,  6.0F, 1.3F, true,  false, 1.6F, 12F),
    SMG("smg",       32,  1, 32, 0.10F, 1.6F, 1, 0.0F,  4.0F, 0.6F, true,  false, 1.4F, 12F),
    SNIPER("sniper",  5, 30, 50, 0.0F,  0.0F, 1, 0.0F, 30.0F, 5.0F, false, false, 5.0F, 14F),
    SHOTGUN("shotgun", 6, 18, 12, 0.0F, 0.0F, 8, 2.5F,  3.5F, 4.5F, false, true,  1.3F, 12F);

    public final String id;
    public final int magazine, interval, reloadTicks, pellets;
    public final float bloom, maxSpread, pelletSpread, damage, recoil, zoom, sightY;
    public final boolean auto, shellByShell;

    GunType(String id, int magazine, int interval, int reloadTicks, float bloom, float maxSpread, int pellets,
            float pelletSpread, float damage, float recoil, boolean auto, boolean shellByShell, float zoom, float sightY) {
        this.id = id;
        this.magazine = magazine;
        this.interval = interval;
        this.reloadTicks = reloadTicks;
        this.bloom = bloom;
        this.maxSpread = maxSpread;
        this.pellets = pellets;
        this.pelletSpread = pelletSpread;
        this.damage = damage;
        this.recoil = recoil;
        this.auto = auto;
        this.shellByShell = shellByShell;
        this.zoom = zoom;
        this.sightY = sightY;
    }

    /** 撃つたびに手で次の弾を送る銃。 */
    public boolean manualAction() {
        return this == SNIPER || this == SHOTGUN;
    }
}
