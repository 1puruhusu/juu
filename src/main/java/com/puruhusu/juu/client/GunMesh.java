package com.puruhusu.juu.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.puruhusu.juu.ClientConfig;
import com.puruhusu.juu.Juu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * 銃の形を一度だけ組み立てて GPU に置き（VertexBuffer）、描くときは呼び出すだけにする。
 * 明るさは頂点に入るので、(モデル, 明るさ, 被弾の色) ごとに1つ持つ。
 */
@Mod.EventBusSubscriber(modid = Juu.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GunMesh extends BlockEntityWithoutLevelRenderer {
    private static final int MAX_MESHES = 96;

    private record Key(BakedModel model, int light, int overlay, boolean shaders) {
    }

    private static final Map<Key, VertexBuffer> CACHE = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, VertexBuffer> eldest) {
            if (size() <= MAX_MESHES) return false;
            eldest.getValue().close();
            return true;
        }
    };
    private static final Map<BakedModel, Wrapped> WRAPPED = new IdentityHashMap<>();
    private static Wrapped current;
    private static GunMesh instance;
    /** テストで参照する、組み立てた回数と、描画にかかった CPU 時間。 */
    static int builds, draws, gpuDraws, vertexBytes;
    static long nanos;

    private GunMesh() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static BlockEntityWithoutLevelRenderer instance() {
        if (instance == null) instance = new GunMesh();
        return instance;
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        CACHE.values().forEach(VertexBuffer::close);
        CACHE.clear();
        WRAPPED.clear();
        current = null;
        event.getModels().replaceAll((id, model) -> isGun(id) ? wrapped(model) : model);
    }

    private static boolean isGun(ResourceLocation id) {
        return id.getNamespace().equals(Juu.MODID)
                && id.getPath().matches("(item/)?(rifle|smg|sniper|shotgun)(_(body|mag|bolt|bolt_back|flash))?");
    }

    private static Wrapped wrapped(BakedModel model) {
        return WRAPPED.computeIfAbsent(model, Wrapped::new);
    }

    /** ItemRenderer に「自前で描くモデル」と伝えるための包み。 */
    private static final class Wrapped extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        Wrapped(BakedModel original) {
            super(original);
            overrides = new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity,
                                          int seed) {
                    BakedModel result = originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
                    return result == null || result == originalModel ? Wrapped.this : wrapped(result);
                }
            };
        }

        BakedModel original() {
            return originalModel;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }

        @Override
        public boolean isCustomRenderer() {
            return true;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            originalModel.applyTransform(context, pose, leftHand);
            current = this;   // 直後に呼ばれる renderByItem で、どのモデルかを知るため
            return this;
        }
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay) {
        if (current == null) return;
        BakedModel model = current.original();
        RenderType type = RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS);
        boolean held = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        long start = System.nanoTime();
        if (held && ClientConfig.GPU_CACHE.get()) {
            draw(model, stack, type, pose, light, overlay);
        } else {   // 画面のアイコンなどは、これまでどおり毎回組み立てる
            emit(model, stack, buffers.getBuffer(type), pose.last(), light, overlay);
        }
        if (context.firstPerson()) {
            nanos += System.nanoTime() - start;
            draws++;
        }
    }

    /** 戦車の部品など、アイテム以外の大きなモデルを描く。 */
    static void drawPart(BakedModel model, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        RenderType type = RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS);
        if (ClientConfig.GPU_CACHE.get()) {
            draw(model, ItemStack.EMPTY, type, pose, light, overlay);
        } else {
            emit(model, ItemStack.EMPTY, buffers.getBuffer(type), pose.last(), light, overlay);
        }
    }

    private static void emit(BakedModel model, ItemStack stack, VertexConsumer out, PoseStack.Pose pose, int light,
                             int overlay) {
        RandomSource random = RandomSource.create(42L);
        for (BakedModel pass : model.getRenderPasses(stack, true)) {
            for (int i = 0; i <= 6; i++) {
                Direction side = i == 6 ? null : Direction.values()[i];
                for (BakedQuad quad : pass.getQuads(null, side, random, ModelData.EMPTY, null)) {
                    out.putBulkData(pose, quad, 1F, 1F, 1F, 1F, light, overlay, true);
                }
            }
        }
    }

    private static void draw(BakedModel model, ItemStack stack, RenderType type, PoseStack pose, int light,
                             int overlay) {
        // シェーダー使用中は Oculus が頂点の形式を拡張するので、別々に持つ
        Key key = new Key(model, light, overlay, shadersInUse());
        VertexBuffer mesh = CACHE.get(key);
        if (mesh == null) {
            BufferBuilder builder = scratch();
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            emit(model, stack, builder, new PoseStack().last(), light, overlay);
            mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
            mesh.bind();
            BufferBuilder.RenderedBuffer built = builder.end();
            vertexBytes = built.drawState().format().getVertexSize();
            mesh.upload(built);
            VertexBuffer.unbind();
            CACHE.put(key, mesh);
            builds++;
        }
        // 面の向きはモデルの座標のままなので、光の向きのほうを逆に回して合わせる
        Vector3f[] lights = shaderLights();
        Matrix3f back = new Matrix3f(pose.last().normal()).transpose();
        type.setupRenderState();
        if (lights != null) {
            RenderSystem.setShaderLights(back.transform(new Vector3f(lights[0])).normalize(),
                    back.transform(new Vector3f(lights[1])).normalize());
        }
        gpuDraws++;
        mesh.bind();
        mesh.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()),
                RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        VertexBuffer.unbind();
        if (lights != null) RenderSystem.setShaderLights(lights[0], lights[1]);
        type.clearRenderState();
    }

    /** 組み立て用の領域は解放されないので、1つだけ作って使い回す。 */
    private static BufferBuilder scratch;

    private static BufferBuilder scratch() {
        if (scratch == null) scratch = new BufferBuilder(1 << 20);
        return scratch;
    }

    private static Field lightField;

    /**
     * いまの光の向き。配布版では名前が難読化されるので、名前ではなく型で探す
     * （RenderSystem の Vector3f[] はこれだけ）。
     */
    static Vector3f[] shaderLights() {
        try {
            if (lightField == null) {
                for (Field field : RenderSystem.class.getDeclaredFields()) {
                    if (field.getType() == Vector3f[].class && Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        lightField = field;
                    }
                }
            }
            if (lightField == null) return null;
            Vector3f[] now = (Vector3f[]) lightField.get(null);
            return now[0] == null ? null : new Vector3f[]{new Vector3f(now[0]), new Vector3f(now[1])};
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    static boolean shadersInUse() {
        if (!ModList.get().isLoaded("oculus")) return false;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            return (Boolean) api.getMethod("isShaderPackInUse").invoke(iris);
        } catch (ReflectiveOperationException e) {
            return true;   // 分からなければ安全側（これまでの描き方）
        }
    }
}
