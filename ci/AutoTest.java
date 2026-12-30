package com.puruhusu.juu.client;

import com.puruhusu.juu.Juu;
import com.puruhusu.juu.RifleItem;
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
            run(server, "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "time set noon",
                    "weather clear", "execute as @p at @s run tp @s ~ ~ ~ 0 0",
                    "item replace entity @p hotbar.0 with juu:rifle{Ammo:30}",
                    "give @p juu:rifle_round 64",
                    "execute at @p run summon minecraft:husk ~ ~ ~12 {NoAI:1b,Health:200f,"
                            + "Attributes:[{Name:\"generic.max_health\",Base:200}]}");
            mc.player.getInventory().selected = 0;
        }
        if (t == 200) { report(mc, "start"); shot(mc, "1_hip.png"); }
        if (t == 210) mc.options.keyUse.setDown(true);
        if (t == 240) shot(mc, "2_aim.png");
        if (t == 250) mc.options.keyAttack.setDown(true);
        if (t == 255) shot(mc, "3_fire.png");
        if (t == 262) mc.options.keyAttack.setDown(false);
        if (t == 290) { report(mc, "after_fire"); mc.options.keyUse.setDown(false); }
        if (t == 300) KeyMapping.click(ClientSetup.RELOAD.getKey());
        if (t == 320) shot(mc, "4_reload.png");
        if (t == 360) { report(mc, "after_reload"); mc.setScreen(new InventoryScreen(mc.player)); }
        if (t == 380) shot(mc, "5_inventory.png");
        if (t == 420) { System.out.println("AUTOTEST done"); mc.stop(); }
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
        System.out.println("AUTOTEST " + label + " item=" + stack.getItem() + " ammo=" + RifleItem.ammo(stack)
                + " reserve=" + RifleItem.reserve(mc.player) + " huskHealth=" + health);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(),
                m -> System.out.println("AUTOTEST screenshot " + name));
    }
}
