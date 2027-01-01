package com.puruhusu.juu.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.GunItem;
import com.puruhusu.juu.GunType;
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
    public static final KeyMapping DODGE = new KeyMapping(
            "key.juu.dodge", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.juu");
    public static final KeyMapping MODE = new KeyMapping(
            "key.juu.mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.juu");

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        // 描画が始まる前に姿勢を登録する（後から増やすと HumanoidModel の switch が配列外になって落ちる）
        RiflePose.POSE.isTwoHanded();
        event.enqueueWork(() -> Juu.GUNS.forEach(gun -> {
            ItemProperties.register(gun.get(), new ResourceLocation(Juu.MODID, "flash"),
                    (stack, level, entity, seed) -> Feedback.showFlash(entity) ? 1F : 0F);
            ItemProperties.register(gun.get(), new ResourceLocation(Juu.MODID, "bare"),
                    (stack, level, entity, seed) -> FirstPerson.detached(stack, entity) ? 1F : 0F);
        }));
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        for (GunType type : GunType.values()) {
            event.register(FirstPerson.part(type, "mag"));
            event.register(FirstPerson.part(type, "bolt"));
        }
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(RELOAD);
        event.register(DODGE);
        event.register(MODE);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Juu.BULLET.get(), BulletRenderer::new);
    }

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("muzzle_light", (gui, graphics, partialTick, width, height) -> {
            int alpha = (int) (Fx.screenLight() * 255F);
            if (alpha > 0) graphics.fill(0, 0, width, height, alpha << 24 | 0xFFB050);
        });
        event.registerAboveAll("scope", (gui, graphics, partialTick, width, height) -> {
            if (ClientEvents.scoped(partialTick)) Feedback.drawScope(graphics, width, height);
        });
        event.registerAboveAll("hitmarker", (gui, graphics, partialTick, width, height) ->
                Feedback.drawHitMarker(graphics, width, height));
        event.registerAboveAll("ammo", (gui, graphics, partialTick, width, height) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            ItemStack stack = mc.player.getMainHandItem();
            if (!(stack.getItem() instanceof GunItem)) return;

            String reserve = mc.player.getAbilities().instabuild
                    ? "∞" : String.valueOf(GunItem.reserve(mc.player));
            String text = GunItem.ammo(stack) + " / " + reserve;
            GunType type = ((GunItem) stack.getItem()).type;
            String mode = I18n.get(GunItem.reloadTicks(stack) > 0 ? "hud.juu.reloading"
                    : !type.auto || GunItem.isSemi(stack) ? "hud.juu.semi" : "hud.juu.auto");
            int color = GunItem.ammo(stack) == 0 ? 0xFF5555 : 0xFFFFFF;
            graphics.drawString(mc.font, text, width - 12 - mc.font.width(text), height - 30, color);
            graphics.drawString(mc.font, mode, width - 12 - mc.font.width(mode), height - 18, 0xAAAAAA);
        });
    }
}
