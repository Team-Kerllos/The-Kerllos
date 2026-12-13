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
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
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
 * 虚无献祭法阵（{@link VoidSacrificeCircleMultiblock}）成型时的立体虚无旋涡与环绕粒子效果。
 *
 * <p>仅在客户端加载与调用：当结构成型时在结构顶部上方 6 格处（{@code y + 1.0 + 6.0}）
 * 呈现半径 3.0 格的虚无基准色（{@code #000080} → {@code #5E6FC9} → {@code #7A8CE6}）多层交错旋转旋涡，
 * 并通过 Lodestone 粒子系统持续生成环绕星辉微粒；多方块结构被破坏后立即停止并清理。</p>
 *
 * <p>光影兼容说明（Oculus / Iris + Complementary 等延迟/TAA 光影）：
 * <ul>
 *   <li>主旋涡与倾角光环在 {@link RenderLevelStageEvent.Stage#AFTER_TRANSLUCENT_BLOCKS} 阶段单次绘制，
 *       固定位于延迟着色之后、{@code depthMask(false)}、{@code disableCull()}、标准半透明分离混合，
 *       彻底消除多张共面 {@code PARTICLE_SHEET_TRANSLUCENT} 粒子写深度在 TAA 抖动下引发的 Z-Fighting 频闪，
 *       也避免自定义 {@code ParticleRenderType} 在 Oculus {@code particles.ordering = mixed} 下被
 *       OPAQUE / TRANSLUCENT 双阶段重复绘制及加色混合污染 G-Buffer（{@code colortex6}/{@code colortex3}）。</li>
 *   <li>环绕星辉微粒统一使用带真实 Alpha 通道的 {@link TheKerllos#VOID_CIRCLE_SPIRAL} 贴图与原版
 *       {@link ParticleRenderType#PARTICLE_SHEET_TRANSLUCENT}，在 Oculus 混合管线中只于半透明阶段渲染一次。</li>
 * </ul>
 * </p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class VoidSacrificeCircleClientEffects {
    private static final ResourceLocation VOID_SPIRAL_TEXTURE =
            new ResourceLocation(TheKerllos.MODID, "textures/particle/void_circle_spiral_particle.png");
    private static final ResourceLocation VOID_CORE_TEXTURE =
            new ResourceLocation(TheKerllos.MODID, "textures/particle/void_absorption_particle.png");

    /** 虚无基准色 #000080（深海虚无蓝）。 */
    private static final float VOID_R = 0.0f;
    private static final float VOID_G = 0.0f;
    private static final float VOID_B = 128.0f / 255.0f;

    /** 中阶过渡虚无色 #2B39B8。 */
    private static final float VOID_MID_R = 43.0f / 255.0f;
    private static final float VOID_MID_G = 57.0f / 255.0f;
    private static final float VOID_MID_B = 184.0f / 255.0f;

    /** 虚无渐变高光色 #5E6FC9。 */
    private static final float VOID_GLOW_R = 94.0f / 255.0f;
    private static final float VOID_GLOW_G = 111.0f / 255.0f;
    private static final float VOID_GLOW_B = 201.0f / 255.0f;

    /** 外沿星辉高光 #7A8CE6。 */
    private static final float VOID_BRIGHT_R = 122.0f / 255.0f;
    private static final float VOID_BRIGHT_G = 140.0f / 255.0f;
    private static final float VOID_BRIGHT_B = 230.0f / 255.0f;

    /** 环绕星辉亮点 #9AAAF8（dot(rgb,rgb) > 1.0，避开 Complementary 营火烟雾 alpha*=0.5 误判）。 */
    private static final float VOID_SPARK_R = 154.0f / 255.0f;
    private static final float VOID_SPARK_G = 170.0f / 255.0f;
    private static final float VOID_SPARK_B = 248.0f / 255.0f;

    private static final long CIRCLE_CHECK_INTERVAL_TICKS = 5L;
    private static final long MOTE_SPAWN_INTERVAL_TICKS = 5L;
    private static final float BASE_RADIUS = VoidSacrificeCircleMultiblock.PARTICLE_RADIUS;
    /** 粒子与旋涡渲染上限距离（格），与物理脉冲可见距离对齐并防止远距离无谓开销。 */
    private static final double MAX_EFFECT_DISTANCE_SQR = 64.0d * 64.0d;
    /** 同时追踪的已成型法阵上限，防止极端场景下客户端缓存无限增长。 */
    private static final int MAX_ACTIVE_CIRCLES = 64;
    /** 超过该刻数未收到 clientTick 刷新即视为区块卸载或方块失效。 */
    private static final long STALE_CIRCLE_TIMEOUT_TICKS = 2L;
    private static final double TWO_PI = Math.PI * 2.0d;

    private static final Vec3 UP_NORMAL = new Vec3(0.0d, 1.0d, 0.0d);
    private static final Vec3 TILTED_NORMAL_A = new Vec3(0.24d, 0.94d, 0.24d).normalize();
    private static final Vec3 TILTED_NORMAL_B = new Vec3(-0.24d, 0.94d, -0.24d).normalize();

    private static final Map<BlockPos, Long> ACTIVE_CIRCLES = new LinkedHashMap<>();
    private static ClientLevel activeLevel;

    private VoidSacrificeCircleClientEffects() {
    }

    private static void ensureLevel(final ClientLevel level) {
        if (activeLevel != level) {
            activeLevel = level;
            ACTIVE_CIRCLES.clear();
        }
    }

    /**
     * 每刻由 {@link VoidSacrificeAltarBlockEntity#clientTick} 调用（已隔离在客户端）。
     * 按 5 刻节流复检结构成型状态并缓存在方块实体中，维护活跃旋涡登记表并生成环绕星辉微粒。
     */
    public static void tick(final Level level, final BlockPos altarPos, final VoidSacrificeAltarBlockEntity altar) {
        if (!level.isClientSide || !(level instanceof ClientLevel clientLevel)) {
            return;
        }
        ensureLevel(clientLevel);

        final long gameTime = clientLevel.getGameTime();
        final boolean wasFormed = altar.wasClientCircleFormed();
        final long lastCheck = altar.getClientLastCircleCheckTick();
        final boolean formed;
        if (lastCheck == Long.MIN_VALUE
                || gameTime < lastCheck
                || gameTime - lastCheck >= CIRCLE_CHECK_INTERVAL_TICKS) {
            formed = VoidSacrificeCircleMultiblock.shouldEmitCrownParticles(clientLevel, altarPos);
            altar.setClientCircleWasFormed(formed);
            altar.setClientLastCircleCheckTick(gameTime);
        } else {
            formed = wasFormed;
        }
        if (!formed || altar.isRemoved()) {
            ACTIVE_CIRCLES.remove(altarPos);
            return;
        }

        final BlockPos immutablePos = altarPos.immutable();
        final Minecraft mc = Minecraft.getInstance();
        final Vec3 center = VoidSacrificeCircleMultiblock.crownCenter(immutablePos);
        // 先做 64 格距离裁剪再登记活跃表，防止远处不可见法阵挤占 64 项上限淘汰近处主特效。
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(center) > MAX_EFFECT_DISTANCE_SQR) {
            ACTIVE_CIRCLES.remove(immutablePos);
            return;
        }
        if (ACTIVE_CIRCLES.size() >= MAX_ACTIVE_CIRCLES && !ACTIVE_CIRCLES.containsKey(immutablePos)) {
            ACTIVE_CIRCLES.remove(ACTIVE_CIRCLES.keySet().iterator().next());
        }
        ACTIVE_CIRCLES.put(immutablePos, gameTime);

        final ParticleStatus particleStatus = mc.options.particles().get();
        if (particleStatus == ParticleStatus.MINIMAL) {
            return;
        }

        final boolean justFormed = !wasFormed;
        final long motePhase = Math.floorMod(immutablePos.hashCode(), MOTE_SPAWN_INTERVAL_TICKS);
        if (!justFormed && Math.floorMod(gameTime + motePhase, MOTE_SPAWN_INTERVAL_TICKS) != 0L) {
            return;
        }

        final Consumer<LodestoneWorldParticle> guardActor = createFormationGuard(altar);
        final int moteCount = particleStatus == ParticleStatus.DECREASED ? 1 : 2;
        spawnVolumetricMotes(clientLevel, center, moteCount, guardActor);
    }

    /** O(1) 守卫：直接读取献祭台方块实体缓存的成型标记，避免在场粒子重复做多方块区块查询。 */
    private static Consumer<LodestoneWorldParticle> createFormationGuard(final VoidSacrificeAltarBlockEntity altar) {
        return particle -> {
            if (altar.isRemoved() || !altar.wasClientCircleFormed()) {
                particle.remove();
            }
        };
    }

    /**
     * 在半透明方块阶段之后单次绘制所有已成型法阵的多层立体旋涡与核心辉光：
     * 写深度关闭（{@code depthMask(false)}）且每层仅 1 张连续旋转四边面，完全杜绝光影 TAA/深度缓冲下的频闪。
     */
    @SubscribeEvent
    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final ClientLevel level = mc.level;
        ensureLevel(level);
        if (level == null || ACTIVE_CIRCLES.isEmpty()) {
            return;
        }
        if (mc.options.particles().get() == ParticleStatus.MINIMAL) {
            return;
        }

        final long now = level.getGameTime();
        ACTIVE_CIRCLES.entrySet().removeIf(entry -> {
            final long lastSeen = entry.getValue();
            if (now < lastSeen || now - lastSeen > STALE_CIRCLE_TIMEOUT_TICKS) {
                return true;
            }
            final BlockEntity be = level.getBlockEntity(entry.getKey());
            return !(be instanceof VoidSacrificeAltarBlockEntity altar)
                    || altar.isRemoved()
                    || !altar.wasClientCircleFormed();
        });
        if (ACTIVE_CIRCLES.isEmpty()) {
            return;
        }

        final Camera camera = event.getCamera();
        final Vec3 cameraPos = camera.getPosition();
        final Frustum frustum = event.getFrustum();
        final List<BlockPos> visibleCircles = new ArrayList<>(ACTIVE_CIRCLES.size());
        for (final BlockPos altarPos : ACTIVE_CIRCLES.keySet()) {
            final Vec3 center = VoidSacrificeCircleMultiblock.crownCenter(altarPos);
            if (isCircleVisible(center, cameraPos, frustum)) {
                visibleCircles.add(altarPos);
            }
        }
        if (visibleCircles.isEmpty()) {
            return;
        }

        final float partialTick = event.getPartialTick();
        final double baseTime = (double) now + (double) partialTick;
        final PoseStack poseStack = event.getPoseStack();
        final Matrix4f poseMatrix = poseStack.last().pose();
        final Matrix3f normalMatrix = poseStack.last().normal();
        final Tesselator tesselator = Tesselator.getInstance();
        final BufferBuilder buffer = tesselator.getBuilder();

        // AFTER_TRANSLUCENT_BLOCKS 位于 RenderType.translucent() 及 Oculus beginTranslucents() 之后。
        // 使用 rendertype_eyes（Oculus 映射到 ShaderKey.ENTITIES_EYES / gbuffers_spidereyes，FULLBRIGHT 且
        // alphaTest > 0.0001）：既不触发 Complementary gbuffers_textured 的营火烟雾“color.a *= 0.5”半透折减，
        // 也不写入 colortex6/colortex3，保证开关光影前后透明度与边缘渐变完全一致。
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
            // 第一批：多层虚无旋涡盘面（固定顺序由底到顶绘制，无深度写入与共面竞争）
            RenderSystem.setShaderTexture(0, VOID_SPIRAL_TEXTURE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            for (final BlockPos altarPos : visibleCircles) {
                final Vec3 center = VoidSacrificeCircleMultiblock.crownCenter(altarPos);
                final double time = baseTime + (Math.floorMod(altarPos.hashCode(), 360) * 0.25d);
                emitVortexSpiralPlanes(buffer, poseMatrix, normalMatrix, center, cameraPos, time);
            }
            tesselator.end();

            // 第二批：中心呼吸虚无核心光晕（朝向相机公告板，带真 Alpha 通道）
            RenderSystem.setShaderTexture(0, VOID_CORE_TEXTURE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            final Quaternionf cameraRotation = camera.rotation();
            for (final BlockPos altarPos : visibleCircles) {
                final Vec3 center = VoidSacrificeCircleMultiblock.crownCenter(altarPos);
                final double time = baseTime + (Math.floorMod(altarPos.hashCode(), 360) * 0.25d);
                emitCoreGlowBillboard(buffer, poseMatrix, normalMatrix, center, cameraPos, cameraRotation, time);
            }
            tesselator.end();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    private static boolean isCircleVisible(final Vec3 center, final Vec3 cameraPos, final Frustum frustum) {
        if (cameraPos.distanceToSqr(center) > MAX_EFFECT_DISTANCE_SQR) {
            return false;
        }
        // 包络旋转 45° 后的方形四角（√2 ≈ 1.414）与呼吸放大余量，避免边缘斜视提前闪隐。
        final double bound = BASE_RADIUS * 1.48d + 0.5d;
        return frustum.isVisible(new AABB(
                center.x - bound, center.y - bound, center.z - bound,
                center.x + bound, center.y + bound, center.z + bound));
    }

    private static float wrapAngle(final double time, final double speed, final double offset) {
        return (float) Math.IEEEremainder(time * speed + offset, TWO_PI);
    }

    private static float sinWave(final double time, final double speed, final double offset) {
        return Mth.sin(wrapAngle(time, speed, offset));
    }

    private static void emitVortexSpiralPlanes(final BufferBuilder buffer, final Matrix4f poseMatrix,
                                               final Matrix3f normalMatrix,
                                               final Vec3 center, final Vec3 cameraPos, final double time) {
        final float breathA = 1.0f + 0.03f * sinWave(time, 0.06d, 0.0d);
        final float breathB = 1.0f + 0.03f * sinWave(time, 0.06d, 1.57d);
        final float colorWaveA = 0.5f + 0.5f * sinWave(time, 0.045d, 0.0d);
        final float colorWaveB = 0.5f + 0.5f * sinWave(time, 0.052d, 2.1d);

        // 1. 主水平深虚无旋涡底盘（双面可见，深海蓝 #000080 ↔ #2B39B8）
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 1.00f * breathA, wrapAngle(time, 0.030d, 0.0d),
                Mth.lerp(colorWaveA, VOID_R, VOID_MID_R),
                Mth.lerp(colorWaveA, VOID_G, VOID_MID_G),
                Mth.lerp(colorWaveA, VOID_B, VOID_MID_B),
                0.86f);

        // 2. 反向内层水平旋涡（轻微抬升 0.06 格形成双层交织旋流与视差）
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y + 0.06d - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 0.84f * breathB, wrapAngle(time, -0.036d, 0.9d),
                Mth.lerp(colorWaveB, VOID_MID_R, VOID_GLOW_R),
                Mth.lerp(colorWaveB, VOID_MID_G, VOID_GLOW_G),
                Mth.lerp(colorWaveB, VOID_MID_B, VOID_GLOW_B),
                0.56f);

        // 3. 上倾角发光旋涡层 A
        final double tiltOffsetY = BASE_RADIUS * 0.10d;
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y + tiltOffsetY - cameraPos.y, center.z - cameraPos.z,
                TILTED_NORMAL_A, BASE_RADIUS * 0.96f * breathA, wrapAngle(time, 0.026d, 0.0d),
                Mth.lerp(colorWaveA, VOID_MID_R, VOID_GLOW_R),
                Mth.lerp(colorWaveA, VOID_MID_G, VOID_GLOW_G),
                Mth.lerp(colorWaveA, VOID_MID_B, VOID_GLOW_B),
                0.62f);

        // 4. 下倾角反向发光旋涡层 B
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y - tiltOffsetY - cameraPos.y, center.z - cameraPos.z,
                TILTED_NORMAL_B, BASE_RADIUS * 0.92f * breathB, wrapAngle(time, -0.024d, 1.05d),
                Mth.lerp(colorWaveB, VOID_GLOW_R, VOID_BRIGHT_R),
                Mth.lerp(colorWaveB, VOID_GLOW_G, VOID_BRIGHT_G),
                Mth.lerp(colorWaveB, VOID_GLOW_B, VOID_BRIGHT_B),
                0.56f);

        // 5. 进动大倾角外环光晕（确保平视与远观依然呈现饱满立体弧面）
        final double precessAngle = Math.IEEEremainder(time * 0.032d, TWO_PI);
        final Vec3 haloNormal = new Vec3(
                Math.cos(precessAngle) * 0.55d,
                0.78d,
                Math.sin(precessAngle) * 0.55d).normalize();
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y - cameraPos.y, center.z - cameraPos.z,
                haloNormal, BASE_RADIUS * 0.80f * breathA, wrapAngle(time, 0.038d, 0.0d),
                Mth.lerp(colorWaveA, VOID_GLOW_R, VOID_BRIGHT_R),
                Mth.lerp(colorWaveA, VOID_GLOW_G, VOID_BRIGHT_G),
                Mth.lerp(colorWaveA, VOID_GLOW_B, VOID_BRIGHT_B),
                0.48f);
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
                                              final Quaternionf cameraRotation, final double time) {
        final float halfSize = BASE_RADIUS * (0.34f + 0.05f * sinWave(time, 0.07d, 0.0d));
        final float alpha = 0.68f + 0.12f * sinWave(time, 0.055d, 0.0d);
        final float spinRad = wrapAngle(time, 0.022d, 0.0d);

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
                0.90f, 0.94f, 1.0f, alpha, 0.0f, 1.0f, camForward.x, camForward.y, camForward.z);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx - rightX + upX, cy - rightY + upY, cz - rightZ + upZ,
                0.90f, 0.94f, 1.0f, alpha, 0.0f, 0.0f, camForward.x, camForward.y, camForward.z);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx + rightX + upX, cy + rightY + upY, cz + rightZ + upZ,
                0.90f, 0.94f, 1.0f, alpha, 1.0f, 0.0f, camForward.x, camForward.y, camForward.z);
        emitEntityVertex(buffer, poseMatrix, normalMatrix,
                cx + rightX - upX, cy + rightY - upY, cz + rightZ - upZ,
                0.90f, 0.94f, 1.0f, alpha, 1.0f, 1.0f, camForward.x, camForward.y, camForward.z);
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

    private static void spawnVolumetricMotes(final Level level, final Vec3 center, final int count,
                                             final Consumer<LodestoneWorldParticle> guardActor) {
        final RandomSource random = level.random;
        for (int i = 0; i < count; i++) {
            final double angle = random.nextDouble() * Math.PI * 2.0d;
            final double radius = BASE_RADIUS * 0.35d + random.nextDouble() * (BASE_RADIUS * 0.65d);
            final double dy = (random.nextDouble() * 2.0d - 1.0d) * (BASE_RADIUS * 0.32d);
            final double px = center.x + Math.cos(angle) * radius;
            final double py = center.y + dy;
            final double pz = center.z + Math.sin(angle) * radius;
            // 沿切线较快旋绕并带轻微竖向沉浮，强化 3D 体积景深。
            final double vx = -Math.sin(angle) * 0.042d;
            final double vy = (dy >= 0.0d ? -1.0d : 1.0d) * (0.005d + random.nextDouble() * 0.008d);
            final double vz = Math.cos(angle) * 0.042d;

            final boolean smallSpark = i == 0;
            WorldParticleBuilder.create(TheKerllos.VOID_CIRCLE_SPIRAL)
                    .setSpritePicker(SimpleParticleOptions.ParticleSpritePicker.FIRST_INDEX)
                    .setRenderType(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT)
                    .setDiscardFunction(SimpleParticleOptions.ParticleDiscardFunctionType.ENDING_CURVE_INVISIBLE)
                    .setScaleData(GenericParticleData.create(0.12f, smallSpark ? 0.22f : 0.34f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.SINE_IN)
                            .build())
                    .setTransparencyData(GenericParticleData.create(0.02f, 0.82f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.SINE_IN)
                            .build())
                    .setColorData(ColorParticleData.create(
                                    VOID_BRIGHT_R, VOID_BRIGHT_G, VOID_BRIGHT_B,
                                    VOID_SPARK_R, VOID_SPARK_G, VOID_SPARK_B)
                            .setEasing(Easing.SINE_IN_OUT)
                            .build())
                    .setSpinData(SpinParticleData.create(smallSpark ? 0.055f : 0.042f)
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
        if (event.getLevel() == activeLevel) {
            ACTIVE_CIRCLES.clear();
            activeLevel = null;
        }
    }

    @SubscribeEvent
    public static void onDisconnect(final ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE_CIRCLES.clear();
        activeLevel = null;
    }
}
