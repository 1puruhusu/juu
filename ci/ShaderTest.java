package com.puruhusu.juu.client;

import com.puruhusu.juu.ClientConfig;
import com.puruhusu.juu.Juu;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** CI 専用。Oculus とシェーダーを入れた状態で、GPU に置く描き方と従来の描き方を撮り比べる。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class ShaderTest {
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
                LevelSettings settings = new LevelSettings("shadertest", GameType.SURVIVAL, false,
                        Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("shadertest", settings,
                        new WorldOptions(1L, false, false),
                        access -> access.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        t++;
        if (t == 60) {
            mc.player.getInventory().selected = 0;
            for (String c : new String[]{"gamerule doDaylightCycle false", "gamerule doMobSpawning false",
                    "gamerule doWeatherCycle false", "weather clear", "time set 3000", "kill @e[type=!player]",
                    "tp @p 0.5 -60 0.5 30 5", "fill 6 -60 4 6 -57 12 minecraft:bricks",
                    "item replace entity @p hotbar.0 with juu:rifle{Ammo:30}"}) {
                server.execute(() -> server.getCommands().performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), c));
            }
        }
        for (int i = 0; i < 2; i++) {
            int b = 300 + i * 200;
            String name = i == 0 ? "gpu" : "old";
            if (t == b) ClientConfig.GPU_CACHE.set(i == 0);
            if (t == b + 40) { GunMesh.nanos = 0; GunMesh.draws = 0; GunMesh.gpuDraws = 0; }
            if (t == b + 100) {
                System.out.println(String.format("AUTOTEST shader %s active=%s avg_us=%.1f draws=%d gpuDraws=%d vertexBytes=%d",
                        name, GunMesh.shadersInUse(), GunMesh.nanos / 1000.0 / Math.max(1, GunMesh.draws),
                        GunMesh.draws, GunMesh.gpuDraws, GunMesh.vertexBytes));
                shot(mc, "shader_" + name + "_1hip.png");
                mc.options.keyUse.setDown(true);
            }
            if (t == b + 130) { shot(mc, "shader_" + name + "_2aim.png"); mc.options.keyUse.setDown(false);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); }
            if (t == b + 170) { shot(mc, "shader_" + name + "_3third.png");
                mc.options.setCameraType(CameraType.FIRST_PERSON); }
        }
        if (t == 700) { System.out.println("AUTOTEST shader done"); mc.stop(); }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), m -> { });
    }
}
