package com.puruhusu.juu.tank;

import net.minecraft.world.phys.Vec3;

/**
 * 戦車の当たり判定と装甲の計算。座標は戦車から見た (右, 上, 前) をブロック単位で扱う（Vec3 の x, y, z）。
 * 車体と砲塔は向きの違う箱で、面ごとに厚さと傾きがある。
 */
public final class TankArmor {
    public enum Part {HULL, TURRET, TRACK_LEFT, TRACK_RIGHT}

    public enum Face {FRONT, SIDE, REAR, TOP}

    /** t は線分上の位置 (0..1)。normal は装甲の面の向き（傾きを含む）。 */
    public record Hit(Part part, Face face, double t, Vec3 point, Vec3 normal, double thickness) {
    }

    /** 砲塔の旋回軸の、前後位置。 */
    public static final double PIVOT = 0.2;

    private record Box(Part part, Vec3 min, Vec3 max) {
    }

    private static final Box HULL = new Box(Part.HULL, new Vec3(-1.05, 0.5, -2.5), new Vec3(1.05, 1.57, 2.5));
    private static final Box TURRET = new Box(Part.TURRET, new Vec3(-0.85, 1.57, -0.85), new Vec3(0.85, 2.45, 1.2));
    private static final Box LEFT = new Box(Part.TRACK_LEFT, new Vec3(-1.55, 0, -2.65), new Vec3(-1.05, 1.0, 2.65));
    private static final Box RIGHT = new Box(Part.TRACK_RIGHT, new Vec3(1.05, 0, -2.65), new Vec3(1.55, 1.0, 2.65));

    /** 線分 a→b が最初に当たる車体か砲塔の面。turret は砲塔の旋回角（度、右回りが正）。 */
    public static Hit armor(Vec3 a, Vec3 b, float turret) {
        Hit hull = clip(HULL, a, b);
        double rad = Math.toRadians(turret);
        Hit top = clip(TURRET, toTurret(a, rad), toTurret(b, rad));
        if (top != null) {
            top = new Hit(top.part, top.face, top.t, a.lerp(b, top.t), fromTurret(top.normal, rad), top.thickness);
        }
        if (hull == null) return top;
        return top == null || hull.t <= top.t ? hull : top;
    }

    /** 履帯に当たるか。当たらなければ null。 */
    public static Hit track(Vec3 a, Vec3 b) {
        Hit left = clip(LEFT, a, b), right = clip(RIGHT, a, b);
        if (left == null) return right;
        return right == null || left.t <= right.t ? left : right;
    }

    private static Vec3 toTurret(Vec3 p, double rad) {
        double f = p.z - PIVOT, cos = Math.cos(rad), sin = Math.sin(rad);
        return new Vec3(p.x * cos - f * sin, p.y, p.x * sin + f * cos + PIVOT);
    }

    private static Vec3 fromTurret(Vec3 n, double rad) {
        double cos = Math.cos(rad), sin = Math.sin(rad);
        return new Vec3(n.x * cos + n.z * sin, n.y, -n.x * sin + n.z * cos);
    }

    private static Hit clip(Box box, Vec3 a, Vec3 b) {
        double[] o = {a.x, a.y, a.z}, d = {b.x - a.x, b.y - a.y, b.z - a.z};
        double[] min = {box.min.x, box.min.y, box.min.z}, max = {box.max.x, box.max.y, box.max.z};
        double enter = 0, exit = 1;
        int axis = -1;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1.0E-9) {
                if (o[i] < min[i] || o[i] > max[i]) return null;
                continue;
            }
            double t1 = (min[i] - o[i]) / d[i], t2 = (max[i] - o[i]) / d[i];
            if (Math.min(t1, t2) > enter) {
                enter = Math.min(t1, t2);
                axis = i;
            }
            exit = Math.min(exit, Math.max(t1, t2));
            if (enter > exit) return null;
        }
        if (axis < 0) return null;   // 内側から始まる線分は数えない
        double sign = d[axis] > 0 ? -1 : 1;
        Face face = axis == 1 ? Face.TOP : axis == 0 ? Face.SIDE : sign > 0 ? Face.FRONT : Face.REAR;
        Vec3 normal = axis == 0 ? new Vec3(sign, 0, 0) : axis == 1 ? new Vec3(0, sign, 0) : new Vec3(0, 0, sign);
        boolean turret = box.part == Part.TURRET;
        double thickness = switch (face) {
            case FRONT -> turret ? 90 : 60;
            case SIDE -> turret ? 60 : 40;
            case REAR -> turret ? 45 : 35;
            case TOP -> turret ? 25 : 20;
        };
        if (box.part == Part.HULL && face == Face.FRONT) normal = new Vec3(0, 0.72, 0.69);   // 傾斜した前面装甲
        return new Hit(box.part, face, enter, a.lerp(b, enter), normal, thickness);
    }

    private TankArmor() {
    }
}
