package com.puruhusu.juu.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.puruhusu.juu.Juu;
import com.puruhusu.juu.Network;
import com.puruhusu.juu.tank.ShellType;
import com.puruhusu.juu.tank.TankEntity;
import com.puruhusu.juu.tank.TankRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;

/** 戦車の操作、照準、カメラ、画面表示。 */
@Mod.EventBusSubscriber(modid = Juu.MODID, value = Dist.CLIENT)
public final class TankClient {
    static final KeyMapping SNIPER = key("tank_sniper", GLFW.GLFW_KEY_LEFT_SHIFT);
    static final KeyMapping BINOCULARS = key("tank_binoculars", GLFW.GLFW_KEY_B);
    static final KeyMapping FREE_LOOK = key("tank_free_look", GLFW.GLFW_KEY_C);
    static final KeyMapping REPAIR = key("tank_repair", GLFW.GLFW_KEY_F);
    static final KeyMapping GEAR_UP = key("tank_gear_up", GLFW.GLFW_KEY_E);
    static final KeyMapping GEAR_DOWN = key("tank_gear_down", GLFW.GLFW_KEY_Q);
    static final KeyMapping LEAVE = key("tank_leave", GLFW.GLFW_KEY_J);

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.juu." + name, InputConstants.Type.KEYSYM, code, "key.categories.juu");
    }

    private static TankEntity tank;
    private static CameraType previousCamera;
    private static boolean fireHeld, freeHeld, binoculars;
    private static float sentTurret, sentPitch;
    private static float shake;
    private static int lastReload;
    /** 巡航の段。-1=後退, 0=停止, 1..3=前進。 */
    private static int gear;
    private static double sniperZoom = 4, distance = 10;
    private static float savedYaw, savedPitch;
    private static Method setPosition;
    /** いま狙っている点までの距離。砲の向きの目印は、この距離で表示する。 */
    private static double range = 60;

    /** 自分が乗っている戦車。乗っていなければ null。 */
    static TankEntity riding() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof TankEntity t ? t : null;
    }

    private static boolean sight() {
        return Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    // ほかの処理の後、ゲームがキーを読む直前に動く
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) return;
        TankEntity now = riding();
        if (event.phase == TickEvent.Phase.START) {
            if (now == null || mc.screen != null) {
                if (now != null) now.inputForward = now.inputTurn = 0;
                return;
            }
            // 乗車中に使うキーが、インベントリや持ち物の操作として働かないようにする
            for (int i = 0; i < mc.options.keyHotbarSlots.length; i++) {
                while (mc.options.keyHotbarSlots[i].consumeClick()) {
                    if (i < ShellType.values().length) send(Network.Tank.SHELL, i, 0);
                }
            }
            while (mc.options.keyInventory.consumeClick() || mc.options.keyDrop.consumeClick()
                    || mc.options.keySwapOffhand.consumeClick()) {
                // 読み捨てる
            }
            while (GEAR_UP.consumeClick()) gear = Math.min(3, gear + 1);
            while (GEAR_DOWN.consumeClick()) gear = Math.max(-1, gear - 1);
            int pedal = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
            if (pedal != 0) gear = 0;   // 自分で踏んだら巡航は解除
            now.inputForward = pedal != 0 ? pedal : gear > 0 ? gear / 3F : gear;
            now.inputTurn = (mc.options.keyRight.isDown() ? 1 : 0) - (mc.options.keyLeft.isDown() ? 1 : 0);
            return;
        }
        if (now != tank) {   // 乗り降り
            if (tank != null) {
                tank.inputForward = tank.inputTurn = 0;
                if (previousCamera != null) mc.options.setCameraType(previousCamera);
            }
            tank = now;
            gear = 0;
            binoculars = freeHeld = false;
            if (now != null) {
                previousCamera = mc.options.getCameraType();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                sentTurret = now.turret;
                sentPitch = now.pitch;
                player.setYRot(now.getYRot() + now.turret);
                player.setXRot(10);
                mc.getSoundManager().play(new EngineSound(now));
                mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal(
                        "左クリック:砲撃  Shift:照準器  B:双眼鏡  C:見回し  1-3:弾  F:修理  Q/E:巡航  J:降車"), false);
            }
        }
        shake *= 0.8F;
        if (tank == null) {
            for (KeyMapping k : new KeyMapping[]{SNIPER, BINOCULARS, REPAIR, GEAR_UP, GEAR_DOWN, LEAVE}) {
                while (k.consumeClick()) {
                    // 乗る前に押した分は捨てる
                }
            }
            return;
        }

        boolean free = mc.screen == null;
        boolean look = free && FREE_LOOK.isDown();
        if (look && !freeHeld) {
            savedYaw = player.getYRot();
            savedPitch = player.getXRot();
        } else if (!look && freeHeld) {   // 見回しをやめたら元の照準に戻る
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
        }
        freeHeld = look;
        while (SNIPER.consumeClick()) {
            binoculars = false;
            mc.options.setCameraType(sight() ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        }
        while (BINOCULARS.consumeClick()) {
            if (!binoculars) {
                savedYaw = player.getYRot();
                savedPitch = player.getXRot();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            } else {
                player.setYRot(savedYaw);
                player.setXRot(savedPitch);
            }
            binoculars = !binoculars;
        }

        // 双眼鏡と見回しの間は、砲塔を動かさない
        if (!binoculars && !look) aim(mc, player);

        boolean fire = free && mc.options.keyAttack.isDown();
        if (fire && !fireHeld) send(Network.Tank.FIRE, 0, 0);
        fireHeld = fire;
        while (REPAIR.consumeClick()) send(Network.Tank.REPAIR, 0, 0);
        while (LEAVE.consumeClick()) send(Network.Tank.DISMOUNT, 0, 0);
        // 装填時間が跳ね上がったら発射した、とみなして画面を揺らす
        if (tank.reload() > lastReload + 40) shake = 1F;
        lastReload = tank.reload();
    }

    private static void send(int action, float a, float b) {
        Network.CHANNEL.sendToServer(new Network.Tank(action, a, b));
    }

    /** 砲塔と砲を、画面の中央が指している場所へ決まった速さで向ける。 */
    private static void aim(Minecraft mc, LocalPlayer player) {
        if (tank.destroyed()) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 from = camera.getPosition();
        Vec3 look = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
        Vec3 start = sight() ? from : from.add(look.scale(Math.max(0, tank.position().distanceTo(from))));
        Vec3 end = from.add(look.scale(200));
        HitResult hit = mc.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        Vec3 target = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
        // 画面の先に戦車があれば、その装甲を狙う（地面ではなく）
        for (TankEntity other : mc.level.getEntitiesOfClass(TankEntity.class,
                new net.minecraft.world.phys.AABB(start, target).inflate(3), t -> t != tank)) {
            Vec3 a = other.toLocal(start), b = other.toLocal(target);
            var armor = com.puruhusu.juu.tank.TankArmor.armor(a, b, other.turret);
            if (armor != null) target = start.lerp(target, armor.t());
        }
        Vec3 to = target.subtract(tank.trunnion(tank.turret));
        range = to.length();
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
        float want = Mth.wrapDegrees(yaw - tank.getYRot());
        float step = tank.turretSpeed();
        tank.turret = Mth.wrapDegrees(tank.turret + Mth.clamp(Mth.wrapDegrees(want - tank.turret), -step, step));
        tank.pitch = Mth.approach(tank.pitch, Mth.clamp(pitch, -20F, 8F), 0.9F);
        if (Math.abs(tank.turret - sentTurret) > 0.05F || Math.abs(tank.pitch - sentPitch) > 0.05F) {
            sentTurret = tank.turret;
            sentPitch = tank.pitch;
            send(Network.Tank.AIM, sentTurret, sentPitch);
        }
    }

    private static double zoom() {
        return binoculars ? 5 : sight() ? sniperZoom : 1;
    }

    // ---- カメラ ----

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        TankEntity t = riding();
        if (t == null) return;
        float partial = (float) event.getPartialTick();
        Vec3 base = t.getPosition(partial);
        float kick = shake * shake;
        if (sight()) {
            float turret = Mth.rotLerp(partial, t.turretO, t.turret);
            float hull = Mth.rotLerp(partial, t.yRotO, t.getYRot());
            event.setPitch(event.getPitch() - kick * 2F);
            double rad = Math.toRadians(turret);
            Vec3 forward = Vec3.directionFromRotation(0, hull), right = Vec3.directionFromRotation(0, hull + 90);
            Vec3 at = base.add(right.scale(Math.sin(rad) * 1.5)).add(forward.scale(0.2 + Math.cos(rad) * 1.5))
                    .add(0, 2.4, 0);
            move(event.getCamera(), at);
        } else {
            Vec3 look = Vec3.directionFromRotation(event.getPitch(), event.getYaw());
            Vec3 pivot = base.add(0, 3.6, 0);
            // 双眼鏡は車長の目の位置から見る
            Vec3 want = binoculars ? base.add(0, 3.1, 0) : pivot.subtract(look.scale(distance));
            HitResult hit = t.level().clip(new ClipContext(pivot, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, t));
            if (hit.getType() != HitResult.Type.MISS) want = hit.getLocation().add(look.scale(0.4));
            event.setPitch(event.getPitch() - kick * 1.5F);
            move(event.getCamera(), want);
        }
    }

    private static void move(Camera camera, Vec3 to) {
        try {
            if (setPosition == null) {   // 引数が Vec3 だけの戻り値なしメソッドは setPosition だけ
                for (Method m : Camera.class.getDeclaredMethods()) {
                    if (m.getReturnType() == void.class && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Vec3.class) {
                        m.setAccessible(true);
                        setPosition = m;
                    }
                }
            }
            if (setPosition != null) setPosition.invoke(camera, to);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (riding() == null) return;
        double zoom = zoom();
        // 右クリックを押している間は、少し寄って見る
        if (zoom == 1 && Minecraft.getInstance().options.keyUse.isDown()) zoom = 2;
        event.setFOV(event.getFOV() / zoom);
    }

    /** ホイールで、照準器の倍率や後ろからの距離を変える。 */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (riding() == null) return;
        double step = Math.signum(event.getScrollDelta());
        if (sight()) sniperZoom = Mth.clamp(sniperZoom + step, 3, 8);
        else distance = Mth.clamp(distance - step, 6, 16);
        event.setCanceled(true);
    }

    /** Shift は照準器に使うので、スニーク（降車）として送らない。 */
    @SubscribeEvent
    public static void onInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
        if (riding() != null) event.getInput().shiftKeyDown = false;
    }

    // ---- 乗車中は手や体を描かず、左右クリックの通常の動作を止める ----

    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (riding() == null) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (riding() != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlayer(RenderPlayerEvent.Pre event) {
        if (event.getEntity().getVehicle() instanceof TankEntity) event.setCanceled(true);
    }

    // ---- 画面表示 ----

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        TankEntity t = riding();
        Minecraft mc = Minecraft.getInstance();
        if (t == null || mc.options.hideGui) return;
        GuiGraphics g = event.getGuiGraphics();
        var font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2;
        if (sight()) {
            int c = 0xFF101010;
            g.fill(cx - 60, cy, cx - 6, cy + 1, c);
            g.fill(cx + 7, cy, cx + 61, cy + 1, c);
            g.fill(cx, cy + 6, cx + 1, cy + 60, c);
            g.fill(cx - 3, cy - 1, cx + 4, cy, c);
            for (int i = 1; i <= 4; i++) g.fill(cx - 5, cy + i * 12, cx + 6, cy + i * 12 + 1, c);
        } else if (!binoculars) {
            g.fill(cx - 4, cy, cx + 5, cy + 1, 0xC0FFFFFF);
            g.fill(cx, cy - 4, cx + 1, cy + 5, 0xC0FFFFFF);
        }
        if (!binoculars) {
            // 砲が実際に向いている先。中央に重なれば狙いどおり
            Camera camera = mc.gameRenderer.getMainCamera();
            Vec3 gun = t.gunDirection(t.turret, t.pitch);
            Vec3 d = t.trunnion(t.turret).add(gun.scale(range)).subtract(camera.getPosition());
            double z = d.dot(new Vec3(camera.getLookVector()));
            if (z > 1) {
                double scale = h / 2.0 / Math.tan(Math.toRadians(mc.options.fov().get() / zoom()) / 2);
                int x = cx - (int) (d.dot(new Vec3(camera.getLeftVector())) / z * scale);
                int y = cy - (int) (d.dot(new Vec3(camera.getUpVector())) / z * scale);
                g.renderOutline(x - 5, y - 5, 11, 11, 0xFFE8E040);
            }
        }
        int x = 10, y = 10;
        g.fill(x - 4, y - 4, x + 150, y + 78, 0x90000000);
        g.drawString(font, "車体 " + (int) t.hp() + " / " + (int) TankEntity.MAX_HP, x, y, t.hp() < 35 ? 0xFF6060 : 0xFFFFFF);
        g.drawString(font, "速度 " + (int) Math.round(Math.abs(t.speed) * 72) + " km/h"
                + (gear == 0 ? "" : gear < 0 ? "  巡航:後退" : "  巡航:" + gear), x, y + 11, 0xFFFFFF);
        String ammo = "";
        if (!mc.player.getAbilities().instabuild) {
            ammo = " ×" + mc.player.getInventory().countItem(TankRegistry.shellItem(t.shell()));
        }
        String next = t.nextShell() == t.shell() ? "" : "  次:" + t.nextShell().label;
        g.drawString(font, t.shell().label + ammo + next, x, y + 22, 0xFFD060);
        int reload = t.reload();
        g.drawString(font, reload > 0 ? "装填中" : "装填完了", x, y + 33, reload > 0 ? 0xFF9040 : 0x60FF60);
        g.fill(x + 50, y + 35, x + 140, y + 39, 0xFF404040);
        g.fill(x + 50, y + 35, x + 50 + (int) (90 * (1 - reload / (float) t.reloadTime())), y + 39, 0xFFE0E0E0);
        String[] names = {"左履帯", "右履帯", "エンジン", "旋回装置", "砲尾"};
        int px = x, py = y + 45;
        for (int i = 0; i < names.length; i++) {
            if (i == 3) {
                px = x;
                py += 11;
            }
            g.drawString(font, names[i], px, py, t.broken(1 << i) ? 0xFF4040 : 0x80C080);
            px += font.width(names[i]) + 8;
        }
        if (t.repairProgress() > 0) {
            g.drawCenteredString(font, "修理中 " + t.repairProgress() * 100 / TankEntity.REPAIR_TICKS + "%", cx, cy + 70, 0xFFFFFF);
        }
    }

    private static final class EngineSound extends AbstractTickableSoundInstance {
        private final TankEntity source;

        EngineSound(TankEntity source) {
            super(TankRegistry.ENGINE.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.source = source;
            looping = true;
            delay = 0;
            volume = 0.6F;
            x = source.getX();
            y = source.getY();
            z = source.getZ();
        }

        @Override
        public void tick() {
            if (source.isRemoved() || source.destroyed() || riding() != source) {
                stop();
                return;
            }
            x = source.getX();
            y = source.getY();
            z = source.getZ();
            float load = Math.abs(source.speed) / 0.34F + Math.abs(source.inputTurn) * 0.3F;
            pitch = 0.8F + Math.min(1F, load) * 0.6F;
            volume = 0.5F + Math.min(1F, load) * 0.5F;
        }
    }

    // ---- 描画の登録 ----

    @Mod.EventBusSubscriber(modid = Juu.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent
        public static void models(ModelEvent.RegisterAdditional event) {
            for (String part : new String[]{"hull", "turret", "barrel"}) {
                event.register(new ResourceLocation(Juu.MODID, "item/tank_" + part));
            }
        }

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TankRegistry.TANK.get(), Renderer::new);
            event.registerEntityRenderer(TankRegistry.SHELL.get(), NoopRenderer::new);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            for (KeyMapping k : new KeyMapping[]{SNIPER, BINOCULARS, FREE_LOOK, REPAIR, GEAR_UP, GEAR_DOWN, LEAVE}) {
                event.register(k);
            }
        }
    }

    private static final class Renderer extends EntityRenderer<TankEntity> {
        Renderer(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 2.2F;
        }

        @Override
        public void render(TankEntity t, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180F - yaw));
            part(pose, buffers, light, "hull");
            if (riding() == t && sight()) {   // 照準器は砲の外を見るので、自分の砲塔と砲は描かない
                pose.popPose();
                return;
            }
            // 砲塔は旋回軸、砲はさらに俯仰軸を中心に回す（モデルの中心 (8, 0, 8) が原点）
            pose.translate(0, 0, -0.2);
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, t.turretO, t.turret)));
            pose.translate(0, 0, 0.2);
            part(pose, buffers, light, "turret");
            pose.translate(0, 1.95, -1.0);
            pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial, t.pitchO, t.pitch)));
            pose.translate(0, -1.95, 1.0);
            part(pose, buffers, light, "barrel");
            pose.popPose();
            super.render(t, yaw, partial, pose, buffers, light);
        }

        private static void part(PoseStack pose, MultiBufferSource buffers, int light, String name) {
            BakedModel model = Minecraft.getInstance().getModelManager()
                    .getModel(new ResourceLocation(Juu.MODID, "item/tank_" + name));
            pose.pushPose();
            pose.translate(-0.5, 0, -0.5);
            GunMesh.drawPart(model, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        @Override
        @SuppressWarnings("deprecation")
        public ResourceLocation getTextureLocation(TankEntity t) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
