package com.puruhusu.juu.client;

import com.puruhusu.juu.Juu;
import com.puruhusu.juu.GunItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** CI 専用。ワールドを作り、撃って、撮影して終了する。配布 jar には入らない。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class AutoTest {
    private static boolean created;
    private static int t;

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;

        if (!created) {
            if (mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                created = true;
                LevelSettings settings = new LevelSettings("autotest", GameType.SURVIVAL, false,
                        Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("autotest", settings,
                        new WorldOptions(1L, false, false),
                        access -> access.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        t++;

        if (t == 100) {
            run(server, "kill @e[type=slime]", "effect give @p minecraft:resistance 100000 4 true",
                    "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "time set noon",
                    "weather clear", "execute as @p at @s run tp @s ~ ~ ~ 0 0",
                    "item replace entity @p hotbar.0 with juu:rifle{Ammo:30}",
                    "give @p juu:rifle_round 64",
                    "execute at @p run summon minecraft:husk ~ ~ ~12 {NoAI:1b,Health:200f,"
                            + "Attributes:[{Name:\"generic.max_health\",Base:200}]}");
            mc.player.getInventory().selected = 0;
        }
        if (t == 200) { report(mc, "start"); checkSounds(mc); shot(mc, "1_hip.png"); }
        if (t == 210) mc.options.keyUse.setDown(true);
        if (t == 240) shot(mc, "2_aim.png");
        if (t == 242) mc.options.keyUse.setDown(false);
        if (t == 260) mc.options.keyAttack.setDown(true);
        if (t == 261) System.out.println("AUTOTEST spread first=" + GunItem.lastSpread);
        if (t == 271) System.out.println("AUTOTEST spread sustained=" + GunItem.lastSpread);
        if (t == 264) shot(mc, "3_fire.png");
        if (t == 266) shot(mc, "4_marker.png");
        if (t == 272) mc.options.keyAttack.setDown(false);
        if (t == 300) { report(mc, "after_auto"); KeyMapping.click(ClientSetup.MODE.getKey()); }
        if (t == 310) { mc.player.setYRot(0F); mc.player.setXRot(-1.2F); mc.options.keyUse.setDown(true); }
        if (t == 330) mc.options.keyAttack.setDown(true);
        if (t == 345) { System.out.println("AUTOTEST spread after_rest=" + GunItem.lastSpread); mc.options.keyAttack.setDown(false); report(mc, "after_semi_head"); }
        if (t == 350) { mc.player.setXRot(0F); run(server, "data merge entity @e[type=husk,limit=1] {Health:1f}"); }
        if (t == 360) mc.options.keyAttack.setDown(true);
        if (t == 363) shot(mc, "5_kill.png");
        if (t == 370) { mc.options.keyAttack.setDown(false); mc.options.keyUse.setDown(false); report(mc, "after_kill"); }
        if (t == 380) KeyMapping.click(ClientSetup.RELOAD.getKey());
        if (t == 400) shot(mc, "6_reload.png");
        if (t == 440) { report(mc, "after_reload"); mc.setScreen(new InventoryScreen(mc.player)); }
        if (t == 455) shot(mc, "7_inventory.png");
        if (t == 460) { mc.setScreen(null); mc.player.setYRot(0F); mc.player.setXRot(10F);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); }
        if (t == 480) { shot(mc, "8_third_back.png");
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }
        if (t == 500) shot(mc, "9_third_front.png");
        if (t == 505) { mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.keyUp.setDown(true); mc.player.setSprinting(true); }
        if (t == 520) { System.out.println("AUTOTEST running sprint=" + mc.player.isSprinting());
            mc.options.keyAttack.setDown(true); }
        if (t == 526) { System.out.println("AUTOTEST firing sprint=" + mc.player.isSprinting());
            shot(mc, "10_run_fire.png"); }
        if (t == 528) { mc.options.keyAttack.setDown(false); mc.options.keyUp.setDown(false);
            report(mc, "after_run_fire"); }
        // 装填の各段階
        if (t == 545) KeyMapping.click(ClientSetup.RELOAD.getKey());
        if (t == 551) shot(mc, "11_reload_a.png");
        if (t == 558) shot(mc, "12_reload_b.png");
        if (t == 564) shot(mc, "13_reload_c.png");
        if (t == 567) shot(mc, "20_reload_c2.png");
        if (t == 578) shot(mc, "14_reload_d.png");
        // 3人称の横から（描画するモデルを回して撮る）
        if (t == 600) { mc.player.setXRot(0F); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            sideView = true; }
        if (t == 620) shot(mc, "15_third_side.png");
        if (t == 622) mc.options.keyAttack.setDown(true);
        if (t == 625) shot(mc, "16_third_fire.png");
        if (t == 626) shot(mc, "18_tracer_a.png");
        if (t == 627) shot(mc, "19_tracer_b.png");
        if (t == 628) { mc.options.keyAttack.setDown(false); mc.options.keyUp.setDown(true); }
        if (t == 640) mc.player.setSprinting(true);
        if (t == 650) shot(mc, "17_third_run.png");
        if (t == 655) { mc.options.keyUp.setDown(false); sideView = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); }
        // 後ろから連射して曳光を撮る
        if (t == 662) { mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setXRot(3F); KeyMapping.click(ClientSetup.MODE.getKey()); }
        if (t == 672) { System.out.println("AUTOTEST tracer before=" + BulletRenderer.drawn);
            mc.options.keyAttack.setDown(true); }
        if (t >= 676 && t <= 680) shot(mc, "21_tracer_" + (t - 676) + ".png");
        if (t == 682) { mc.options.keyAttack.setDown(false);
            System.out.println("AUTOTEST tracer after=" + BulletRenderer.drawn); }
        if (t == 690) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        // 歩きながら構えても銃が揺れないこと（時刻を変えて2枚撮る）
        if (t == 695) { mc.player.setXRot(0F); mc.options.keyUse.setDown(true); mc.options.keyUp.setDown(true); }
        if (t == 713) shot(mc, "22_walk_a.png");
        if (t == 716) shot(mc, "23_walk_b.png");
        if (t == 718) System.out.println("AUTOTEST walking bob=" + mc.player.bob
                + " bobSetting=" + mc.options.bobView().get());
        if (t == 720) { mc.options.keyUse.setDown(false); mc.options.keyUp.setDown(false); }
        // カメラ演出: 右に歩く、振り向く、覗きながら歩く
        if (t == 725) mc.options.keyRight.setDown(true);
        if (t == 745) { System.out.println("AUTOTEST camera strafe " + CameraMotion.state()); shot(mc, "24_strafe.png"); }
        if (t == 746) mc.options.keyRight.setDown(false);
        if (t > 750 && t < 765) mc.player.setYRot(mc.player.getYRot() + 6F);
        if (t == 763) System.out.println("AUTOTEST camera turn " + CameraMotion.state());
        if (t == 770) { mc.options.keyUse.setDown(true); mc.options.keyUp.setDown(true); }
        if (t == 790) System.out.println("AUTOTEST camera aimwalk " + CameraMotion.state());
        if (t == 792) { mc.options.keyUse.setDown(false); mc.options.keyUp.setDown(false); }
        // 追加した銃: 腰 → 構え → 射撃 → 送り動作 → 装填
        String[] guns = {"smg", "sniper", "shotgun"};
        String[] rounds = {"pistol_round", "sniper_round", "shotgun_shell"};
        if (t >= 800 && t < 800 + 200 * guns.length) {
            int i = (t - 800) / 200, u = (t - 800) % 200;
            String g = guns[i];
            if (u == 0) { mc.player.setYRot(0F); mc.player.setXRot(0F);
                run(server, "kill @e[type=husk]", "kill @e[type=slime]", "clear @p",
                        "item replace entity @p hotbar.0 with juu:" + g + "{Ammo:4}",
                        "give @p juu:" + rounds[i] + " 20",
                        "execute at @p run summon minecraft:husk ~ ~ ~8 {NoAI:1b,Health:500f,"
                                + "Attributes:[{Name:\"generic.max_health\",Base:500}]}"); }
            if (u == 40) { report(mc, g + " start"); shot(mc, g + "_1_hip.png"); }
            if (u == 45) mc.options.keyUse.setDown(true);
            if (u == 70) shot(mc, g + "_2_aim.png");
            if (u == 72) mc.options.keyAttack.setDown(true);
            if (u == 73) mc.options.keyAttack.setDown(false);
            if (u == 74) shot(mc, g + "_3_fire.png");
            if (u == 82) report(mc, g + " one_shot");
            if (u == 100) mc.options.keyUse.setDown(false);
            if (u == 110) mc.options.keyAttack.setDown(true);
            if (u == 111) mc.options.keyAttack.setDown(false);
            if (u == 122) shot(mc, g + "_4_cycle.png");
            if (u == 145) { report(mc, g + " two_shots"); KeyMapping.click(ClientSetup.RELOAD.getKey()); }
            if (u == 153) shot(mc, g + "_5_reload.png");
            if (u == 199) report(mc, g + " reloaded");
        }
        // 映像効果: 材質の違う壁と水面を撃つ
        int f = t - (800 + 200 * guns.length);
        if (f == 0) {
            mc.player.setYRot(0F); mc.player.setXRot(0F);
            run(server, "kill @e[type=!player]", "clear @p",
                    "item replace entity @p hotbar.0 with juu:rifle{Ammo:30}", "give @p juu:rifle_round 64",
                    "execute as @p at @s run tp @s 100.5 ~ 100.5 0 0");
        }
        if (f == 20) run(server, "execute at @p run fill ~-4 ~ ~6 ~-3 ~3 ~6 minecraft:stone_bricks",
                "execute at @p run fill ~-2 ~ ~6 ~-1 ~3 ~6 minecraft:oak_planks",
                "execute at @p run fill ~0 ~ ~6 ~1 ~3 ~6 minecraft:iron_block",
                "execute at @p run fill ~2 ~ ~6 ~3 ~3 ~6 minecraft:dirt",
                "execute at @p run fill ~4 ~ ~6 ~5 ~3 ~6 minecraft:white_concrete");
        float[] yaws = {30F, 14F, -5F, -23F, -35F};
        for (int i = 0; i < yaws.length; i++) {
            int at = 60 + i * 30;
            if (f == at - 5) { mc.player.setYRot(yaws[i]); mc.player.setXRot(2F); }
            if (f == at) mc.options.keyAttack.setDown(true);
            if (f == at + 6) shot(mc, "fx_" + i + "_fire.png");
            if (f == at + 10) mc.options.keyAttack.setDown(false);
            if (f == at + 14) shot(mc, "fx_" + i + "_after.png");
        }
        if (f == 220) { mc.player.setYRot(0F); mc.player.setXRot(5F); }
        if (f == 250) { shot(mc, "fx_5_holes.png"); run(server, "time set midnight"); }
        if (f == 290) mc.options.keyAttack.setDown(true);
        if (f == 294) shot(mc, "fx_6_night.png");
        if (f == 296) shot(mc, "fx_7_night.png");
        if (f == 300) mc.options.keyAttack.setDown(false);
        if (f == 310) { run(server, "time set noon", "execute at @p run fill ~-3 ~-1 ~3 ~3 ~-1 ~8 minecraft:water"); 
            mc.player.setYRot(0F); mc.player.setXRot(18F); }
        if (f == 340) mc.options.keyAttack.setDown(true);
        if (f == 345) shot(mc, "fx_8_water.png");
        if (f == 350) mc.options.keyAttack.setDown(false);
        // 着弾だけを各材質の面に出して、銃に隠れずに撮る
        if (f == 351) mc.player.setXRot(-3F);
        if (f == 385 || f == 405) {
            int z = net.minecraft.util.Mth.floor(mc.player.getZ()) + 6;
            for (int dx = -5; dx <= 5; dx += 2) {
                for (int k = 0; k < 3; k++) {
                    var at = new net.minecraft.world.phys.Vec3(100.5 + dx + k * 0.15, mc.player.getY() + 2.4 - k * 0.2, z);
                    Fx.impact(0, at, new net.minecraft.world.phys.Vec3(0, 0, 1), net.minecraft.core.Direction.NORTH,
                            net.minecraft.core.BlockPos.containing(at.x, at.y, z + 0.5));
                }
            }
        }
        if (f == 388) shot(mc, "fx_9_impact_a.png");
        if (f == 412) shot(mc, "fx_9_impact_b.png");
        // 無敵時間: 同じ tick に2回のダメージが両方入ること
        if (f == 414) run(server, "execute at @p run summon minecraft:husk ~3 ~ ~ {NoAI:1b,Tags:[\"iframe\"],Health:100f,"
                + "Attributes:[{Name:\"generic.max_health\",Base:100}]}");
        if (f == 416) run(server, "damage @e[tag=iframe,limit=1] 5 minecraft:player_attack by @p",
                "damage @e[tag=iframe,limit=1] 5 minecraft:player_attack by @p");
        if (f == 418) server.execute(() -> server.overworld().getAllEntities().forEach(e -> {
            if (e.getTags().contains("iframe")) System.out.println("AUTOTEST iframe mob health="
                    + ((net.minecraft.world.entity.LivingEntity) e).getHealth());
        }));
        // 相手のいないダメージは従来どおり（2回目は無効）
        if (f == 414) run(server, "execute at @p run summon minecraft:husk ~-3 ~ ~ {NoAI:1b,Tags:[\"env\"],Health:100f,"
                + "Attributes:[{Name:\"generic.max_health\",Base:100}]}");
        if (f == 416) run(server, "damage @e[tag=env,limit=1] 5 minecraft:generic",
                "damage @e[tag=env,limit=1] 5 minecraft:generic");
        if (f == 418) server.execute(() -> server.overworld().getAllEntities().forEach(e -> {
            if (e.getTags().contains("env")) System.out.println("AUTOTEST env mob health="
                    + ((net.minecraft.world.entity.LivingEntity) e).getHealth());
        }));
        parkour(mc, server, f - 430);
        animations(mc, server, f - 650);
        gear(mc, server, f - 950);
        mesh(mc, server, f - 1250);
        tank(mc, server, f - 1520);
        if (f == 430 + 520 + 300 + 260 + 780) { System.out.println("AUTOTEST fx casings=" + Fx.casings + " impacts=" + Fx.impacts
                + " holes=" + Fx.holes); System.out.println("AUTOTEST done"); mc.stop(); }
    }

    private static boolean sideView;

    @SubscribeEvent
    public static void turn(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        if (!sideView) return;
        event.getPoseStack().pushPose();
        event.getPoseStack().mulPose(com.mojang.math.Axis.YP.rotationDegrees(90F));
    }

    @SubscribeEvent
    public static void unturn(net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        if (sideView) event.getPoseStack().popPose();
    }

    private static void checkSounds(Minecraft mc) {
        for (String n : new String[]{"rifle_shot", "rifle_dry", "rifle_mode", "rifle_mag_out", "rifle_mag_in",
                "rifle_bolt", "hit", "headshot", "kill",
                "smg_shot", "sniper_shot", "shotgun_shot", "casing"}) {
            var events = mc.getSoundManager().getSoundEvent(new net.minecraft.resources.ResourceLocation(Juu.MODID, n));
            System.out.println("AUTOTEST sound " + n + " " + (events == null ? "MISSING" : "ok"));
        }
    }

    /** パルクール: 南(+Z)向きで、各動作の前後の位置と回数を記録する。 */
    private static void parkour(Minecraft mc, net.minecraft.server.MinecraftServer server, int p) {
        if (p < 0 || p > 210) return;
        var o = mc.options;
        if (p == 0) run(server, "kill @e[type=!player]", "clear @p", "effect clear @p",
                "fill 200 -61 200 230 -61 260 minecraft:stone", "fill 200 -60 200 230 -50 260 minecraft:air",
                "tp @p 205.5 -60 202.5 0 0");
        // 二度押しの回避: 後・左・前。1回だけでは動かないことも確かめる
        if (p == 20) say(mc, "single before");
        if (p == 21) o.keyDown.setDown(true);
        if (p == 22) o.keyDown.setDown(false);
        if (p == 35) say(mc, "single after");
        KeyMapping[] keys = {o.keyDown, o.keyLeft, o.keyUp};
        String[] names = {"back", "left", "forward"};
        for (int i = 0; i < 3; i++) {
            int b = 50 + i * 20;
            if (p == b - 5) say(mc, names[i] + " before");
            if (p == b || p == b + 3) keys[i].setDown(true);
            if (p == b + 1 || p == b + 4) keys[i].setDown(false);
            if (p == b + 14) say(mc, names[i] + " after");
        }
        // 2段の壁をよじ登る
        if (p == 110) run(server, "fill 213 -60 213 217 -59 216 minecraft:bricks", "tp @p 215.5 -60 212.0 0 0");
        if (p == 125) { say(mc, "climb before"); o.keyUp.setDown(true); o.keyJump.setDown(true); }
        if (p == 132) shot(mc, "pk_2_climb.png");
        if (p == 148) { say(mc, "climb after"); o.keyUp.setDown(false); o.keyJump.setDown(false); }
        // 壁蹴り
        if (p == 160) run(server, "fill 220 -60 222 224 -52 222 minecraft:bricks", "tp @p 222.5 -60 221.5 0 0");
        if (p == 175) o.keyJump.setDown(true);
        if (p == 177) o.keyJump.setDown(false);
        if (p == 180) { say(mc, "walljump before"); o.keyJump.setDown(true); }
        if (p == 183) { say(mc, "walljump after"); o.keyJump.setDown(false); }
        if (p == 200) System.out.println("AUTOTEST parkour dodges=" + ParkourClient.dodges + " climbs="
                + ParkourClient.climbs + " walljumps=" + ParkourClient.walljumps);
    }

    /** 動きの途中を、一人称と3人称の後ろから撮る。 */
    private static void animations(Minecraft mc, net.minecraft.server.MinecraftServer server, int p) {
        if (p < 0 || p > 290) return;
        var o = mc.options;
        for (int view = 0; view < 2; view++) {
            int b = view * 140;
            String v = view == 0 ? "fp" : "tp";
            if (p == b) { o.setCameraType(view == 0 ? net.minecraft.client.CameraType.FIRST_PERSON
                    : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                run(server, "clear @p", "tp @p 210.5 -60 205.5 0 10"); }
            if (p == b + 20 || p == b + 23) o.keyLeft.setDown(true);
            if (p == b + 21 || p == b + 24) o.keyLeft.setDown(false);
            if (p == b + 27) shot(mc, "anim_" + v + "_1_dodge.png");
            if (p == b + 45) run(server, "tp @p 215.5 -60 212.0 0 10");
            if (p == b + 60) { o.keyUp.setDown(true); o.keyJump.setDown(true); }
            if (p == b + 65) shot(mc, "anim_" + v + "_2_climb.png");
            if (p == b + 69) shot(mc, "anim_" + v + "_3_climb.png");
            if (p == b + 85) { o.keyUp.setDown(false); o.keyJump.setDown(false);
                run(server, "tp @p 222.5 -60 221.5 0 10"); }
            if (p == b + 100) o.keyJump.setDown(true);
            if (p == b + 102) o.keyJump.setDown(false);
            if (p == b + 105) o.keyJump.setDown(true);
            if (p == b + 108) o.keyJump.setDown(false);
            if (p == b + 110) shot(mc, "anim_" + v + "_4_kick.png");
        }
        if (p == 285) { o.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            System.out.println("AUTOTEST anim dodges=" + ParkourClient.dodges + " climbs=" + ParkourClient.climbs
                    + " walljumps=" + ParkourClient.walljumps); }
    }

    /** 装備: 着た見た目、暗視、双眼鏡、GPS、背嚢、道具の効果。 */
    private static void gear(Minecraft mc, net.minecraft.server.MinecraftServer server, int p) {
        if (p < 0 || p > 270) return;
        var o = mc.options;
        if (p == 0) run(server, "kill @e[type=!player]", "clear @p", "effect clear @p", "tp @p 210.5 -60 205.5 0 5",
                "item replace entity @p armor.head with juu:helmet", "item replace entity @p armor.chest with juu:plate_vest",
                "item replace entity @p armor.legs with juu:combat_pants",
                "item replace entity @p armor.feet with juu:combat_boots", "item replace entity @p hotbar.0 with juu:gps",
                "item replace entity @p hotbar.1 with juu:night_vision", "item replace entity @p hotbar.2 with juu:binoculars",
                "item replace entity @p hotbar.3 with juu:backpack", "item replace entity @p hotbar.4 with juu:first_aid_kit",
                "item replace entity @p hotbar.5 with juu:canteen", "item replace entity @p hotbar.6 with juu:ration",
                "item replace entity @p hotbar.7 with juu:sleeping_bag",
                "item replace entity @p hotbar.8 with juu:entrenching_tool");
        if (p == 20) { o.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); mc.player.getInventory().selected = 8; }
        if (p == 35) shot(mc, "gear_1_front.png");
        if (p == 36) o.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        if (p == 45) shot(mc, "gear_2_back.png");
        if (p == 46) { o.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.player.getInventory().selected = 0;
            run(server, "time set midnight"); }
        if (p == 55) o.keyUse.setDown(true);
        if (p == 57) o.keyUse.setDown(false);
        if (p == 75) shot(mc, "gear_3_night_off.png");
        if (p == 76) KeyMapping.click(GearClient.NVG_KEY.getKey());
        if (p == 95) shot(mc, "gear_4_night_on.png");
        if (p == 96) o.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        if (p == 105) shot(mc, "gear_5_goggles.png");
        if (p == 106) { KeyMapping.click(GearClient.NVG_KEY.getKey()); o.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            run(server, "time set noon"); mc.player.getInventory().selected = 2; }
        if (p == 115) o.keyUse.setDown(true);
        if (p == 135) shot(mc, "gear_6_binoculars.png");
        if (p == 136) { o.keyUse.setDown(false); mc.player.getInventory().selected = 3; }
        if (p == 145) o.keyUse.setDown(true);
        if (p == 147) o.keyUse.setDown(false);
        if (p == 160) { shot(mc, "gear_7_backpack.png"); }
        if (p == 162 && mc.screen != null) mc.player.closeContainer();
        if (p == 165) { mc.player.getInventory().selected = 4; run(server, "damage @p 14 minecraft:generic"); }
        if (p == 175) { say(mc, "aid before"); o.keyUse.setDown(true); }
        if (p == 245) { o.keyUse.setDown(false); say(mc, "aid after");
            System.out.println("AUTOTEST gear armor=" + mc.player.getArmorValue()); }
        if (p == 250) { mc.player.getInventory().selected = 7; run(server, "time set midnight"); }
        if (p == 258) o.keyUse.setDown(true);
        if (p == 260) o.keyUse.setDown(false);
        if (p == 268) System.out.println("AUTOTEST gear daytime=" + (mc.level.getDayTime() % 24000));
    }

    /** GPU に置く描き方と従来の描き方で、見た目と CPU 時間を比べる。 */
    private static void mesh(Minecraft mc, net.minecraft.server.MinecraftServer server, int p) {
        if (p < 0 || p > 230) return;
        var o = mc.options;
        if (p == 0) { o.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); mc.player.getInventory().selected = 0;
            run(server, "kill @e[type=!player]", "time set noon", "clear @p", "tp @p 210.5 -60 205.5 30 5",
                    "item replace entity @p hotbar.0 with juu:rifle{Ammo:30}"); }
        for (int i = 0; i < 2; i++) {
            int b = 10 + i * 100;
            String name = i == 0 ? "gpu" : "old";
            if (p == b) com.puruhusu.juu.ClientConfig.GPU_CACHE.set(i == 0);
            if (p == b + 20) { GunMesh.nanos = 0; GunMesh.draws = 0; }
            if (p == b + 70) { System.out.println(String.format("AUTOTEST mesh %s avg_us=%.1f draws=%d builds=%d", name,
                    GunMesh.nanos / 1000.0 / Math.max(1, GunMesh.draws), GunMesh.draws, GunMesh.builds));
                shot(mc, "mesh_" + name + "_hip.png"); }
            if (p == b + 72) o.keyUse.setDown(true);
            if (p == b + 85) shot(mc, "mesh_" + name + "_aim.png");
            if (p == b + 86) o.keyUse.setDown(false);
        }
        if (p == 210) { com.puruhusu.juu.ClientConfig.GPU_CACHE.set(true);
            o.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }
        if (p == 225) shot(mc, "mesh_gpu_third.png");
    }

    private static com.puruhusu.juu.tank.TankEntity mine, enemy;

    private static com.puruhusu.juu.tank.TankEntity spawnTank(MinecraftServer server, double x, double z, float yaw) {
        var level = server.overworld();
        var t = com.puruhusu.juu.tank.TankRegistry.TANK.get().create(level);
        t.moveTo(x, -60, z, yaw, 0);
        level.addFreshEntity(t);
        return t;
    }

    private static void tankLog(Minecraft mc, String label) {
        var mineNow = TankClient.riding();
        System.out.println(String.format("AUTOTEST tank %s riding=%s x=%.1f z=%.1f yaw=%.0f turret=%.1f reload=%d shell=%s"
                        + " enemyHp=%.0f result=[%s]", label, mineNow != null, mineNow == null ? 0 : mineNow.getX(),
                mineNow == null ? 0 : mineNow.getZ(), mineNow == null ? 0 : mineNow.getYRot(),
                mineNow == null ? 0 : mineNow.turret, mineNow == null ? 0 : mineNow.reload(),
                mineNow == null ? "-" : mineNow.shell(), enemy == null ? -1 : enemy.hp(),
                com.puruhusu.juu.tank.TankEntity.lastResult));
    }

    /** 走行、旋回、照準器、各部への射撃を確かめる。南 (+z) が yaw 0。 */
    private static void tank(Minecraft mc, MinecraftServer server, int p) {
        if (p < 0 || p > 760) return;
        var o = mc.options;
        // War Thunder 準拠の操作: Shift で降りない、見回し中は砲塔が止まる、巡航、J で降車
        if (p == 642) { KeyMapping.click(TankClient.SNIPER.getKey()); o.keyShift.setDown(true); }
        if (p == 662) { tankLog(mc, "shift_held sight=" + o.getCameraType().isFirstPerson()); o.keyShift.setDown(false);
            TankClient.FREE_LOOK.setDown(true); }
        if (p == 664) mc.player.setYRot(mc.player.getYRot() + 90);
        if (p == 690) { tankLog(mc, "free_look"); shot(mc, "tank_8_freelook.png"); TankClient.FREE_LOOK.setDown(false);
            KeyMapping.click(TankClient.GEAR_UP.getKey()); }
        if (p == 730) { tankLog(mc, "cruise"); shot(mc, "tank_9_cruise.png"); KeyMapping.click(TankClient.GEAR_DOWN.getKey()); }
        if (p == 750) KeyMapping.click(TankClient.LEAVE.getKey());
        if (p == 758) { tankLog(mc, "left"); }
        if (p == 0) {
            o.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            run(server, "kill @e[type=!player]", "time set noon", "clear @p", "gamemode creative @p",
                    "tp @p 300.5 -60 300.5 0 10");
        }
        if (p == 10) server.execute(() -> mine = spawnTank(server, 300.5, 303.5, 0));
        if (p == 20) server.execute(() -> server.getPlayerList().getPlayers().get(0).startRiding(mine));
        if (p == 40) { long vectorArrays = java.util.Arrays.stream(com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredFields())
                    .filter(x -> x.getType() == org.joml.Vector3f[].class).count();
            System.out.println("AUTOTEST tank lights=" + (GunMesh.shaderLights() != null) + " vectorArrayFields=" + vectorArrays
                    + " meshBuilds=" + GunMesh.builds); tankLog(mc, "mounted"); shot(mc, "tank_1_third.png"); o.keyUp.setDown(true); }
        if (p == 90) { tankLog(mc, "forward"); o.keyRight.setDown(true); }
        if (p == 120) { tankLog(mc, "turned"); o.keyUp.setDown(false); o.keyRight.setDown(false);
            shot(mc, "tank_2_driven.png"); }
        if (p == 150) { mc.player.setYRot(mc.player.getYRot() + 70); mc.player.setXRot(12); }
        if (p == 240) { tankLog(mc, "traverse"); shot(mc, "tank_3_traverse.png"); }
        // 正面の敵戦車（こちらを向いている）を置いて、照準器で撃つ
        if (p == 250) {
            var me = TankClient.riding();
            double rad = Math.toRadians(me.getYRot());
            double x = me.getX() - Math.sin(rad) * 22, z = me.getZ() + Math.cos(rad) * 22;
            float yaw = me.getYRot() + 180;
            server.execute(() -> enemy = spawnTank(server, x, z, yaw));
            mc.player.setYRot(me.getYRot()); mc.player.setXRot(0);
        }
        if (p == 340) KeyMapping.click(TankClient.SNIPER.getKey());
        if (p == 348) aimAt(mc, enemy.toWorld(new net.minecraft.world.phys.Vec3(0, 1.2, 2.4)));
        if (p == 370) { tankLog(mc, "sight"); shot(mc, "tank_4_sight.png"); o.keyAttack.setDown(true); }
        if (p == 372) { o.keyAttack.setDown(false); shot(mc, "tank_5_fire.png"); }
        if (p == 385) { tankLog(mc, "after_ap"); shot(mc, "tank_6_hit.png"); }
        // 敵を斜めに向けて跳弾を見る
        if (p == 390) server.execute(() -> enemy.setYRot(enemy.getYRot() + 68));
        if (p == 460) { o.keyAttack.setDown(true); }
        if (p == 462) o.keyAttack.setDown(false);
        if (p == 475) { tankLog(mc, "angled"); KeyMapping.click(o.keyHotbarSlots[1].getKey()); }
        if (p == 478) { tankLog(mc, "selected next=" + TankClient.riding().nextShell()); KeyMapping.click(o.keyHotbarSlots[1].getKey()); }
        if (p == 484) tankLog(mc, "switched");
        if (p == 495) { shot(mc, "tank_7_after.png"); }
        // 側面を浅い角度で撃つと弾かれる
        if (p == 500) server.execute(() -> {
            var a = new net.minecraft.world.phys.Vec3(-1.55, 1.2, -1);
            var b = new net.minecraft.world.phys.Vec3(-0.55, 1.2, 3.5);
            var hit = com.puruhusu.juu.tank.TankArmor.armor(a, b, 0);
            enemy.onShell(com.puruhusu.juu.tank.ShellType.AP, hit, false, enemy.toWorld(b).subtract(enemy.toWorld(a)),
                    40, null);
            System.out.println("AUTOTEST tank grazing result=[" + com.puruhusu.juu.tank.TankEntity.lastResult + "]");
            mine.breakTrack(com.puruhusu.juu.tank.TankArmor.Part.TRACK_LEFT, null);
        });
        if (p == 505) { o.keyUp.setDown(true); tankLog(mc, "track_broken"); }
        if (p == 530) { tankLog(mc, "cannot_move"); o.keyUp.setDown(false); }
        if (p == 532) KeyMapping.click(TankClient.REPAIR.getKey());
        if (p == 640) {
            System.out.println("AUTOTEST tank repaired leftBroken=" + TankClient.riding().broken(1)); }
    }

    private static void aimAt(Minecraft mc, net.minecraft.world.phys.Vec3 target) {
        var d = target.subtract(mc.gameRenderer.getMainCamera().getPosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    private static void say(Minecraft mc, String label) {
        var pl = mc.player;
        System.out.println(String.format("AUTOTEST pk %s x=%.2f y=%.2f z=%.2f pose=%s hp=%.1f", label,
                pl.getX(), pl.getY(), pl.getZ(), pl.getPose(), pl.getHealth()));
    }

    private static void run(MinecraftServer server, String... commands) {
        server.execute(() -> {
            for (String c : commands) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
            }
        });
    }

    private static void report(Minecraft mc, String label) {
        ItemStack stack = mc.player.getMainHandItem();
        float health = mc.level.getEntitiesOfClass(Husk.class, new AABB(mc.player.blockPosition()).inflate(32))
                .stream().map(Husk::getHealth).findFirst().orElse(-1F);
        System.out.println("AUTOTEST " + label + " item=" + stack.getItem() + " ammo=" + GunItem.ammo(stack)
                + " reserve=" + GunItem.reserve(mc.player) + " huskHealth=" + health
                + " semi=" + GunItem.isSemi(stack) + " shots=" + Feedback.shots
                + " hits(body,head,kill)=" + java.util.Arrays.toString(Feedback.HITS));
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(),
                m -> System.out.println("AUTOTEST screenshot " + name));
    }
}
