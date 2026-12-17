// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import team.lodestar.lodestone.systems.easing.Easing;
import team.lodestar.lodestone.systems.particle.SimpleParticleOptions;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.data.GenericParticleData;
import team.lodestar.lodestone.systems.particle.data.color.ColorParticleData;
import team.lodestar.lodestone.systems.particle.data.spin.SpinParticleData;
import team.lodestar.lodestone.systems.particle.world.LodestoneWorldParticle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 本源仪式阵（{@link SourceRitualArrayMultiblock}）成型时的顶部悬空本源旋涡渲染与 Lodestone 粒子效果。
 *
 * <p>仅在客户端加载与调用：当 11×9×11 本源仪式阵成型时，在中心本源仪式台上方
 * （{@code y + 1.0 + 8.0 = y + 9.0}，悬于顶部石砖墙尖端 2 格之上，高度与半径均略大于虚无仪式阵）
 * 持续呈现以本源主题色（{@code #129A6E} → {@code #22E2A2} → {@code #5CF0C0} → {@code #9AFCE0}）
 * 渐变着色、稳定旋转的多层星辉旋涡（{@code comet_azur_vortex}）与中心核心辉光，并通过 Lodestone
 * 粒子系统持续生成环绕星辉微粒；多方块结构被破坏后立即停止并清理。</p>
 *
 * <p>光影兼容策略与 {@link VoidRitualArrayClientEffects} / {@link VoidSacrificeCircleClientEffects} 一致：
 * 主旋涡平面在 {@link RenderLevelStageEvent.Stage#AFTER_TRANSLUCENT_BLOCKS} 阶段通过
 * {@code rendertype_eyes} + {@code depthMask(false)} + {@code disableCull()} 单次绘制，
 * 避免 Oculus / Iris + Complementary TAA 深度写冲突频闪、G-Buffer 污染及半透折减；
 * 环绕星辉微粒采用 {@link ParticleRenderType#PARTICLE_SHEET_TRANSLUCENT} 与真 Alpha 通道贴图，
 * 且颜色满足 {@code dot(rgb, rgb) > 1.0} 以避开光影营火烟雾半透折减误判。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class SourceRitualArrayClientEffects {
    private static final ResourceLocation SOURCE_VORTEX_TEXTURE =
            new ResourceLocation(TheKerllos.MODID, "textures/particle/source_ritual_array_vortex_particle.png");
    private static final ResourceLocation SOURCE_CORE_TEXTURE =
            new ResourceLocation(TheKerllos.MODID, "textures/particle/source_absorption_particle.png");

    /** 本源深翠底色 #129A6E。 */
    private static final float SOURCE_DEEP_R = 18.0f / 255.0f;
    private static final float SOURCE_DEEP_G = 154.0f / 255.0f;
    private static final float SOURCE_DEEP_B = 110.0f / 255.0f;

    /** 本源基准色 #22E2A2。 */
    private static final float SOURCE_R = 34.0f / 255.0f;
    private static final float SOURCE_G = 226.0f / 255.0f;
    private static final float SOURCE_B = 162.0f / 255.0f;

    /** 本源中阶辉光色 #5CF0C0。 */
    private static final float SOURCE_GLOW_R = 92.0f / 255.0f;
    private static final float SOURCE_GLOW_G = 240.0f / 255.0f;
    private static final float SOURCE_GLOW_B = 192.0f / 255.0f;

    /** 外沿晶光高光 #9AFCE0（dot(rgb,rgb) > 2.0，光影安全）。 */
    private static final float SOURCE_BRIGHT_R = 154.0f / 255.0f;
    private static final float SOURCE_BRIGHT_G = 252.0f / 255.0f;
    private static final float SOURCE_BRIGHT_B = 224.0f / 255.0f;

    /** 环绕星辉亮点 #D2FFF2（dot(rgb,rgb) > 2.5，避开 Complementary 营火烟雾 alpha*=0.5 误判）。 */
    private static final float SOURCE_SPARK_R = 210.0f / 255.0f;
    private static final float SOURCE_SPARK_G = 255.0f / 255.0f;
    private static final float SOURCE_SPARK_B = 242.0f / 255.0f;

    private static final long ARRAY_CHECK_INTERVAL_TICKS = 5L;
    private static final long MOTE_SPAWN_INTERVAL_TICKS = 5L;
    private static final float BASE_RADIUS = SourceRitualArrayMultiblock.PARTICLE_RADIUS;
    /** 粒子与旋涡渲染上限距离（格）。 */
    private static final double MAX_EFFECT_DISTANCE_SQR = 64.0d * 64.0d;
    /** 同时追踪的已成型本源仪式阵上限，防止极端场景下客户端缓存无限增长。 */
    private static final int MAX_ACTIVE_ARRAYS = 64;
    /** 超过该刻数未收到 clientTick 刷新即视为区块卸载或方块失效。 */
    private static final long STALE_ARRAY_TIMEOUT_TICKS = 2L;
    /** 连续时间取模周期（1 小时），避免长时运行存档的 float 精度退化。 */
    private static final long TIME_WRAP_TICKS = 72000L;

    private static final Vec3 UP_NORMAL = new Vec3(0.0d, 1.0d, 0.0d);

    private static final Map<BlockPos, Long> ACTIVE_ARRAYS = new LinkedHashMap<>();
    private static ClientLevel activeLevel;

    private SourceRitualArrayClientEffects() {
    }

    private static void ensureLevel(final ClientLevel level) {
        if (activeLevel != level) {
            activeLevel = level;
            ACTIVE_ARRAYS.clear();
        }
    }

    /**
     * 每刻由 {@link DemoCraftingBlockEntity#clientTick} 调用（已隔离在客户端）。
     * 按 5 刻节流复检 11×9×11 结构成型状态并缓存在方块实体中，维护活跃旋涡登记表并生成环绕星辉微粒。
     */
    public static void tick(final Level level, final BlockPos tablePos, final DemoCraftingBlockEntity table) {
        if (!level.isClientSide || !(level instanceof ClientLevel clientLevel) || !table.isSource()) {
            return;
        }
        ensureLevel(clientLevel);

        final long gameTime = clientLevel.getGameTime();
        final boolean wasFormed = table.wasClientArrayFormed();
        final long lastCheck = table.getClientLastArrayCheckTick();
        final boolean formed;
        if (lastCheck == Long.MIN_VALUE
                || gameTime < lastCheck
                || gameTime - lastCheck >= ARRAY_CHECK_INTERVAL_TICKS) {
            formed = SourceRitualArrayMultiblock.shouldEmitCrownParticles(clientLevel, tablePos);
            table.setClientArrayWasFormed(formed);
            table.setClientLastArrayCheckTick(gameTime);
        } else {
            formed = wasFormed;
        }
        if (!formed || table.isRemoved()) {
            ACTIVE_ARRAYS.remove(tablePos);
            return;
        }

        final BlockPos immutablePos = tablePos.immutable();
        if (ACTIVE_ARRAYS.size() >= MAX_ACTIVE_ARRAYS && !ACTIVE_ARRAYS.containsKey(immutablePos)) {
            ACTIVE_ARRAYS.remove(ACTIVE_ARRAYS.keySet().iterator().next());
        }
        ACTIVE_ARRAYS.put(immutablePos, gameTime);

        final Minecraft mc = Minecraft.getInstance();
        final ParticleStatus particleStatus = mc.options.particles().get();
        if (particleStatus == ParticleStatus.MINIMAL) {
            return;
        }
        final Vec3 center = SourceRitualArrayMultiblock.crownCenter(immutablePos);
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(center) > MAX_EFFECT_DISTANCE_SQR) {
            return;
        }

        final boolean justFormed = !wasFormed;
        final long motePhase = Math.floorMod(immutablePos.hashCode(), MOTE_SPAWN_INTERVAL_TICKS);
        if (!justFormed && Math.floorMod(gameTime + motePhase, MOTE_SPAWN_INTERVAL_TICKS) != 0L) {
            return;
        }

        final Consumer<LodestoneWorldParticle> guardActor = createFormationGuard(table);
        final int moteCount = particleStatus == ParticleStatus.DECREASED ? 1 : 2;
        spawnPerimeterMotes(clientLevel, center, moteCount, guardActor);
    }

    /** O(1) 守卫：直接读取本源仪式台方块实体缓存的成型标记，避免在场粒子重复做 246 格区块校验。 */
    private static Consumer<LodestoneWorldParticle> createFormationGuard(final DemoCraftingBlockEntity table) {
        return particle -> {
            if (table.isRemoved() || !table.isSource() || !table.wasClientArrayFormed()) {
                particle.remove();
            }
        };
    }

    /**
     * 在半透明方块阶段之后单次绘制所有已成型本源仪式阵的旋转本源旋涡层与中心辉光。
     */
    @SubscribeEvent
    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final ClientLevel level = mc.level;
        ensureLevel(level);
        if (level == null || ACTIVE_ARRAYS.isEmpty()) {
            return;
        }
        if (mc.options.particles().get() == ParticleStatus.MINIMAL) {
            return;
        }

        final long now = level.getGameTime();
        ACTIVE_ARRAYS.entrySet().removeIf(entry -> {
            final long lastSeen = entry.getValue();
            if (now < lastSeen || now - lastSeen > STALE_ARRAY_TIMEOUT_TICKS) {
                return true;
            }
            final BlockEntity be = level.getBlockEntity(entry.getKey());
            return !(be instanceof DemoCraftingBlockEntity table)
                    || !table.isSource()
                    || table.isRemoved()
                    || !table.wasClientArrayFormed();
        });
        if (ACTIVE_ARRAYS.isEmpty()) {
            return;
        }

        final Camera camera = event.getCamera();
        final Vec3 cameraPos = camera.getPosition();
        final Frustum frustum = event.getFrustum();
        final List<BlockPos> visibleArrays = new ArrayList<>(ACTIVE_ARRAYS.size());
        for (final BlockPos tablePos : ACTIVE_ARRAYS.keySet()) {
            final Vec3 center = SourceRitualArrayMultiblock.crownCenter(tablePos);
            if (isArrayVisible(center, cameraPos, frustum)) {
                visibleArrays.add(tablePos);
            }
        }
        if (visibleArrays.isEmpty()) {
            return;
        }

        final float partialTick = event.getPartialTick();
        final float baseTime = (float) (now % TIME_WRAP_TICKS) + partialTick;
        final PoseStack poseStack = event.getPoseStack();
        final Matrix4f poseMatrix = poseStack.last().pose();
        final Matrix3f normalMatrix = poseStack.last().normal();
        final Tesselator tesselator = Tesselator.getInstance();
        final BufferBuilder buffer = tesselator.getBuilder();

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.setShader(GameRenderer::getRendertypeEyesShader);

        try {
            // 第一批：多层旋转本源星辉旋涡（由下到上固定绘制，无深度写冲突与共面闪烁）
            RenderSystem.setShaderTexture(0, SOURCE_VORTEX_TEXTURE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            for (final BlockPos tablePos : visibleArrays) {
                final Vec3 center = SourceRitualArrayMultiblock.crownCenter(tablePos);
                final float time = baseTime + (Math.floorMod(tablePos.hashCode(), 360) * 0.25f);
                emitVortexPlanes(buffer, poseMatrix, normalMatrix, center, cameraPos, time);
            }
            tesselator.end();

            // 第二批：中心呼吸本源核心光晕（朝向相机公告板）
            RenderSystem.setShaderTexture(0, SOURCE_CORE_TEXTURE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            final Quaternionf cameraRotation = camera.rotation();
            for (final BlockPos tablePos : visibleArrays) {
                final Vec3 center = SourceRitualArrayMultiblock.crownCenter(tablePos);
                final float time = baseTime + (Math.floorMod(tablePos.hashCode(), 360) * 0.25f);
                emitCoreGlowBillboard(buffer, poseMatrix, normalMatrix, center, cameraPos, cameraRotation, time);
            }
            tesselator.end();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    private static boolean isArrayVisible(final Vec3 center, final Vec3 cameraPos, final Frustum frustum) {
        if (cameraPos.distanceToSqr(center) > MAX_EFFECT_DISTANCE_SQR) {
            return false;
        }
        final double bound = BASE_RADIUS + 0.6d;
        return frustum.isVisible(new AABB(
                center.x - bound, center.y - bound, center.z - bound,
                center.x + bound, center.y + bound, center.z + bound));
    }

    private static void emitVortexPlanes(final BufferBuilder buffer, final Matrix4f poseMatrix,
                                         final Matrix3f normalMatrix,
                                         final Vec3 center, final Vec3 cameraPos, final float time) {
        final float breathA = 1.0f + 0.025f * Mth.sin(time * 0.055f);
        final float breathB = 1.0f + 0.03f * Mth.sin(time * 0.055f + 1.57f);
        final float colorWaveA = 0.5f + 0.5f * Mth.sin(time * 0.042f);
        final float colorWaveB = 0.5f + 0.5f * Mth.sin(time * 0.050f + 2.0f);

        // 1. 下层反向慢旋内环映影（下沉 0.16 格，反向旋转增强旋涡立体层次）
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y - 0.16d - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 0.78f * breathB, -time * 0.018f + 0.78f,
                Mth.lerp(colorWaveB, SOURCE_R, SOURCE_GLOW_R),
                Mth.lerp(colorWaveB, SOURCE_G, SOURCE_GLOW_G),
                Mth.lerp(colorWaveB, SOURCE_B, SOURCE_GLOW_B),
                0.54f);

        // 2. 主水平本源星辉旋涡（稳定旋转，深翠至本源基准色 #129A6E ↔ #22E2A2）
        final float mainSpin = time * 0.024f;
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 1.00f * breathA, mainSpin,
                Mth.lerp(colorWaveA, SOURCE_DEEP_R, SOURCE_R),
                Mth.lerp(colorWaveA, SOURCE_DEEP_G, SOURCE_G),
                Mth.lerp(colorWaveA, SOURCE_DEEP_B, SOURCE_B),
                0.88f);

        // 3. 上层同步晶光旋涡罩面（微抬 0.07 格，#5CF0C0 ↔ #9AFCE0 突出旋臂与星点）
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y + 0.07d - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 1.03f * breathA, mainSpin,
                Mth.lerp(colorWaveB, SOURCE_GLOW_R, SOURCE_BRIGHT_R),
                Mth.lerp(colorWaveB, SOURCE_GLOW_G, SOURCE_BRIGHT_G),
                Mth.lerp(colorWaveB, SOURCE_GLOW_B, SOURCE_BRIGHT_B),
                0.62f);
    }

    private static void emitOrientedQuad(final BufferBuilder buffer, final Matrix4f poseMatrix,
                                         final Matrix3f normalMatrix,
                                         final double rx, final double ry, final double rz,
                                         final Vec3 normal, final float halfSize, final float spinRad,
                                         final float r, final float g, final float b, final float a) {
        final Vec3 ref = Math.abs(normal.y) > 0.99d ? new Vec3(1.0d, 0.0d, 0.0d) : UP_NORMAL;
        final Vec3 tangentU = ref.cross(normal).normalize();
        final Vec3 tangentV = normal.cross(tangentU).normalize();

        final float cos = Mth.cos(spinRad);
        final float sin = Mth.sin(spinRad);
        final float rightX = (float) (tangentU.x * cos + tangentV.x * sin) * halfSize;
        final float rightY = (float) (tangentU.y * cos + tangentV.y * sin) * halfSize;
        final float rightZ = (float) (tangentU.z * cos + tangentV.z * sin) * halfSize;
        final float upX = (float) (-tangentU.x * sin + tangentV.x * cos) * halfSize;
        final float upY = (float) (-tangentU.y * sin + tangentV.y * cos) * halfSize;
        final float upZ = (float) (-tangentU.z * sin + tangentV.z * cos) * halfSize;

        final float cx = (float) rx;
        final float cy = (float) ry;
        final float cz = (float) rz;
        final float nx = (float) normal.x;
        final float ny = (float) normal.y;
        final float nz = (float) normal.z;

        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx - rightX - upX, cy - rightY - upY, cz - rightZ - upZ,
                r, g, b, a, 0.0f, 1.0f, nx, ny, nz);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx - rightX + upX, cy - rightY + upY, cz - rightZ + upZ,
                r, g, b, a, 0.0f, 0.0f, nx, ny, nz);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx + rightX + upX, cy + rightY + upY, cz + rightZ + upZ,
                r, g, b, a, 1.0f, 0.0f, nx, ny, nz);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx + rightX - upX, cy + rightY - upY, cz + rightZ - upZ,
                r, g, b, a, 1.0f, 1.0f, nx, ny, nz);
    }

    private static void emitCoreGlowBillboard(final BufferBuilder buffer, final Matrix4f poseMatrix,
                                              final Matrix3f normalMatrix,
                                              final Vec3 center, final Vec3 cameraPos,
                                              final Quaternionf cameraRotation, final float time) {
        final float halfSize = BASE_RADIUS * (0.24f + 0.04f * Mth.sin(time * 0.065f));
        final float alpha = 0.62f + 0.12f * Mth.sin(time * 0.052f);
        final float spinRad = time * 0.020f;

        final Vector3f camRight = new Vector3f(1.0f, 0.0f, 0.0f).rotate(cameraRotation);
        final Vector3f camUp = new Vector3f(0.0f, 1.0f, 0.0f).rotate(cameraRotation);
        final Vector3f camForward = new Vector3f(0.0f, 0.0f, 1.0f).rotate(cameraRotation);
        final float cos = Mth.cos(spinRad);
        final float sin = Mth.sin(spinRad);

        final float rightX = (camRight.x * cos + camUp.x * sin) * halfSize;
        final float rightY = (camRight.y * cos + camUp.y * sin) * halfSize;
        final float rightZ = (camRight.z * cos + camUp.z * sin) * halfSize;
        final float upX = (-camRight.x * sin + camUp.x * cos) * halfSize;
        final float upY = (-camRight.y * sin + camUp.y * cos) * halfSize;
        final float upZ = (-camRight.z * sin + camUp.z * cos) * halfSize;

        final float cx = (float) (center.x - cameraPos.x);
        final float cy = (float) (center.y - cameraPos.y);
        final float cz = (float) (center.z - cameraPos.z);

        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx - rightX - upX, cy - rightY - upY, cz - rightZ - upZ,
                0.86f, 1.0f, 0.94f, alpha, 0.0f, 1.0f, camForward.x, camForward.y, camForward.z);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx - rightX + upX, cy - rightY + upY, cz - rightZ + upZ,
                0.86f, 1.0f, 0.94f, alpha, 0.0f, 0.0f, camForward.x, camForward.y, camForward.z);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx + rightX + upX, cy + rightY + upY, cz + rightZ + upZ,
                0.86f, 1.0f, 0.94f, alpha, 1.0f, 0.0f, camForward.x, camForward.y, camForward.z);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx + rightX - upX, cy + rightY - upY, cz + rightZ - upZ,
                0.86f, 1.0f, 0.94f, alpha, 1.0f, 1.0f, camForward.x, camForward.y, camForward.z);
    }

    private static void emitEntityVertex(final BufferBuilder buffer, final Matrix4f poseMatrix,
                                         final Matrix3f normalMatrix,
                                         final float x, final float y, final float z,
                                         final float r, final float g, final float b, final float a,
                                         final float u, final float v,
                                         final float nx, final float ny, final float nz) {
        buffer.vertex(poseMatrix, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normalMatrix, nx, ny, nz)
                .endVertex();
    }

    private static void spawnPerimeterMotes(final Level level, final Vec3 center, final int count,
                                            final Consumer<LodestoneWorldParticle> guardActor) {
        final RandomSource random = level.random;
        for (int i = 0; i < count; i++) {
            final double angle = random.nextDouble() * Math.PI * 2.0d;
            final double radius = BASE_RADIUS * (0.40d + random.nextDouble() * 0.56d);
            final double dy = (random.nextDouble() * 2.0d - 1.0d) * 0.50d;
            final double px = center.x + Math.cos(angle) * radius;
            final double py = center.y + dy;
            final double pz = center.z + Math.sin(angle) * radius;
            final double vx = -Math.sin(angle) * 0.038d;
            final double vy = (dy >= 0.0d ? -1.0d : 1.0d) * (0.004d + random.nextDouble() * 0.007d);
            final double vz = Math.cos(angle) * 0.038d;

            final boolean smallSpark = i == 0;
            WorldParticleBuilder.create(TheKerllos.SOURCE_RITUAL_ARRAY_VORTEX)
                    .setSpritePicker(SimpleParticleOptions.ParticleSpritePicker.FIRST_INDEX)
                    .setRenderType(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT)
                    .setDiscardFunction(SimpleParticleOptions.ParticleDiscardFunctionType.ENDING_CURVE_INVISIBLE)
                    .setScaleData(GenericParticleData.create(0.15f, smallSpark ? 0.28f : 0.44f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.SINE_IN)
                            .build())
                    .setTransparencyData(GenericParticleData.create(0.02f, 0.80f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.SINE_IN)
                            .build())
                    .setColorData(ColorParticleData.create(
                                    SOURCE_BRIGHT_R, SOURCE_BRIGHT_G, SOURCE_BRIGHT_B,
                                    SOURCE_SPARK_R, SOURCE_SPARK_G, SOURCE_SPARK_B)
                            .setEasing(Easing.SINE_IN_OUT)
                            .build())
                    .setSpinData(SpinParticleData.create(smallSpark ? 0.048f : 0.036f)
                            .randomSpinOffset(random)
                            .build())
                    .setMotion(vx, vy, vz)
                    .setFrictionStrength(0.99f)
                    .setLifetime(45 + random.nextInt(15))
                    .setFullBrightLighting()
                    .enableNoClip()
                    .disableCull()
                    .enableForcedSpawn()
                    .addTickActor(guardActor)
                    .spawn(level, px, py, pz);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() == Minecraft.getInstance().level) {
            ACTIVE_ARRAYS.clear();
            activeLevel = null;
        }
    }

    @SubscribeEvent
    public static void onDisconnect(final ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE_ARRAYS.clear();
        activeLevel = null;
    }
}
