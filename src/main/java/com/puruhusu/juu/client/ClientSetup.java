package com.puruhusu.juu.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.RifleItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Juu.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    public static final KeyMapping RELOAD = new KeyMapping(
            "key.juu.reload", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.juu");
    public static final KeyMapping MODE = new KeyMapping(
            "key.juu.mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.juu");

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        // 描画が始まる前に姿勢を登録する（後から増やすと HumanoidModel の switch が配列外になって落ちる）
        RiflePose.POSE.isTwoHanded();
        event.enqueueWork(() -> ItemProperties.register(Juu.RIFLE.get(),
                new ResourceLocation(Juu.MODID, "flash"),
                (stack, level, entity, seed) -> Feedback.showFlash(entity) ? 1F : 0F));
        event.enqueueWork(() -> ItemProperties.register(Juu.RIFLE.get(),
                new ResourceLocation(Juu.MODID, "bare"),
                (stack, level, entity, seed) -> FirstPerson.detached(stack, entity) ? 1F : 0F));
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        event.register(FirstPerson.MAG);
        event.register(FirstPerson.BOLT);
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(RELOAD);
        event.register(MODE);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Juu.BULLET.get(), BulletRenderer::new);
    }

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("hitmarker", (gui, graphics, partialTick, width, height) ->
                Feedback.drawHitMarker(graphics, width, height));
        event.registerAboveAll("ammo", (gui, graphics, partialTick, width, height) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            ItemStack stack = mc.player.getMainHandItem();
            if (!(stack.getItem() instanceof RifleItem)) return;

            String reserve = mc.player.getAbilities().instabuild
                    ? "∞" : String.valueOf(RifleItem.reserve(mc.player));
            String text = RifleItem.ammo(stack) + " / " + reserve;
            String mode = I18n.get(RifleItem.reloadTicks(stack) > 0 ? "hud.juu.reloading"
                    : RifleItem.isSemi(stack) ? "hud.juu.semi" : "hud.juu.auto");
            int color = RifleItem.ammo(stack) == 0 ? 0xFF5555 : 0xFFFFFF;
            graphics.drawString(mc.font, text, width - 12 - mc.font.width(text), height - 30, color);
            graphics.drawString(mc.font, mode, width - 12 - mc.font.width(mode), height - 18, 0xAAAAAA);
        });
    }
}
