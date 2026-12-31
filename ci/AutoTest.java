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
        if (t == 264) shot(mc, "3_fire.png");
        if (t == 266) shot(mc, "4_marker.png");
        if (t == 272) mc.options.keyAttack.setDown(false);
        if (t == 300) { report(mc, "after_auto"); KeyMapping.click(ClientSetup.MODE.getKey()); }
        if (t == 310) { mc.player.setYRot(0F); mc.player.setXRot(-1.2F); mc.options.keyUse.setDown(true); }
        if (t == 330) mc.options.keyAttack.setDown(true);
        if (t == 345) { mc.options.keyAttack.setDown(false); report(mc, "after_semi_head"); }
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
        if (t == 800 + 200 * guns.length) { System.out.println("AUTOTEST done"); mc.stop(); }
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
                "smg_shot", "sniper_shot", "shotgun_shot"}) {
            var events = mc.getSoundManager().getSoundEvent(new net.minecraft.resources.ResourceLocation(Juu.MODID, n));
            System.out.println("AUTOTEST sound " + n + " " + (events == null ? "MISSING" : "ok"));
        }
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
