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
 * <p>仅在客户端加载与调用：以 11×9×11 本源仪式阵是否成型为界，成型后在中心本源仪式台上方
 * （{@code y + 1.0 + 8.0 = y + 9.0}，悬于顶部石砖墙尖端 2 格之上，高度与半径均略大于虚无仪式阵）
 * 平滑淡入呈现以本源主题色（{@code #129A6E} → {@code #22E2A2} → {@code #5CF0C0} → {@code #9AFCE0}）
 * 渐变着色、稳定旋转的多层螺旋法阵（{@code sigil_spiral}）与中心核心辉光，并通过 Lodestone
 * 粒子系统持续生成环绕星辉微粒；多方块结构被破坏后立即转入平滑淡出并收束清理在场微粒。</p>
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
    /** 成型后顶部法阵淡入时长（刻，1.0 秒）。 */
    private static final float FADE_IN_TICKS = 20.0f;
    /** 破坏失成型后顶部法阵淡出时长（刻，0.8 秒）。 */
    private static final float FADE_OUT_TICKS = 16.0f;
    /** 失成型后在场环绕微粒收敛淡出的最大剩余寿命（刻）。 */
    private static final int MOTE_FADE_OUT_TICKS = 12;
    private static final float BASE_RADIUS = SourceRitualArrayMultiblock.PARTICLE_RADIUS;
    /** 粒子与旋涡渲染上限距离（格）。 */
    private static final double MAX_EFFECT_DISTANCE_SQR = 64.0d * 64.0d;
    /** 同时追踪的本源仪式阵特效上限，防止极端场景下客户端缓存无限增长。 */
    private static final int MAX_ACTIVE_ARRAYS = 64;
    /** 超过该刻数未收到 clientTick 刷新即视为中心仪式台被破坏或失效，转入平滑淡出。 */
    private static final long STALE_ARRAY_TIMEOUT_TICKS = 2L;
    private static final double TWO_PI = Math.PI * 2.0d;

    private static final Vec3 UP_NORMAL = new Vec3(0.0d, 1.0d, 0.0d);

    private static final Map<BlockPos, ArrayState> ACTIVE_ARRAYS = new LinkedHashMap<>();
    private static ClientLevel activeLevel;

    private SourceRitualArrayClientEffects() {
    }

    private static final class ArrayState {
        long lastTickTime;
        long lastStepTime;
        float prevFade;
        float fade;
        boolean targetFormed;

        ArrayState(final long now) {
            this.lastTickTime = now;
            this.lastStepTime = now;
            this.prevFade = 0.0f;
            this.fade = 0.0f;
            this.targetFormed = true;
        }

        void stepTo(final long now) {
            if (now == this.lastStepTime) {
                return;
            }
            if (now < this.lastStepTime) {
                this.lastStepTime = now;
                this.prevFade = this.fade;
                return;
            }
            final long delta = Math.min(now - this.lastStepTime, 20L);
            final float stepPerTick = this.targetFormed ? (1.0f / FADE_IN_TICKS) : (-1.0f / FADE_OUT_TICKS);
            final float beforeLastTick = Mth.clamp(this.fade + stepPerTick * (delta - 1L), 0.0f, 1.0f);
            this.prevFade = beforeLastTick;
            this.fade = Mth.clamp(beforeLastTick + stepPerTick, 0.0f, 1.0f);
            this.lastStepTime = now;
        }

        float easedFade(final float partialTick) {
            final float linear = Mth.lerp(Mth.clamp(partialTick, 0.0f, 1.0f), this.prevFade, this.fade);
            return linear * linear * (3.0f - 2.0f * linear);
        }

        boolean isFinishedFadingOut() {
            return !this.targetFormed && this.fade <= 0.0f && this.prevFade <= 0.0f;
        }
    }

    private static void ensureLevel(final ClientLevel level) {
        if (activeLevel != level) {
            activeLevel = level;
            ACTIVE_ARRAYS.clear();
        }
    }

    /**
     * 每刻由 {@link DemoCraftingBlockEntity#clientTick} 调用（已隔离在客户端）。
     * 按 5 刻节流复检 11×9×11 结构成型状态并缓存在方块实体中，以是否成型为界驱动平滑淡入/淡出与环绕微粒。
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

        final BlockPos immutablePos = tablePos.immutable();
        final ArrayState existing = ACTIVE_ARRAYS.get(immutablePos);
        if (!formed || table.isRemoved()) {
            if (existing != null) {
                existing.targetFormed = false;
                existing.lastTickTime = gameTime;
                existing.stepTo(gameTime);
            }
            return;
        }

        final Minecraft mc = Minecraft.getInstance();
        final Vec3 center = SourceRitualArrayMultiblock.crownCenter(immutablePos);
        // 先做 64 格距离裁剪再登记活跃表，防止远处不可见仪式阵挤占 64 项上限淘汰近处主特效。
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(center) > MAX_EFFECT_DISTANCE_SQR) {
            if (existing != null) {
                existing.targetFormed = false;
                existing.lastTickTime = gameTime;
            }
            return;
        }
        final ArrayState state;
        if (existing != null) {
            state = existing;
        } else {
            if (ACTIVE_ARRAYS.size() >= MAX_ACTIVE_ARRAYS) {
                ACTIVE_ARRAYS.remove(ACTIVE_ARRAYS.keySet().iterator().next());
            }
            state = new ArrayState(gameTime);
            ACTIVE_ARRAYS.put(immutablePos, state);
        }
        state.targetFormed = true;
        state.lastTickTime = gameTime;
        state.stepTo(gameTime);

        final ParticleStatus particleStatus = mc.options.particles().get();
        if (particleStatus == ParticleStatus.MINIMAL) {
            return;
        }

        final boolean justFormed = !wasFormed;
        final long motePhase = Math.floorMod(immutablePos.hashCode(), MOTE_SPAWN_INTERVAL_TICKS);
        if (!justFormed && Math.floorMod(gameTime + motePhase, MOTE_SPAWN_INTERVAL_TICKS) != 0L) {
            return;
        }

        final float fadeFactor = Math.max(0.25f, state.easedFade(1.0f));
        final Consumer<LodestoneWorldParticle> guardActor = createFormationGuard(table);
        final int moteCount = particleStatus == ParticleStatus.DECREASED ? 1 : 2;
        spawnPerimeterMotes(clientLevel, center, moteCount, fadeFactor, guardActor);
    }

    /** O(1) 守卫：失成型或方块实体移除时缩短剩余寿命，使在场环绕微粒沿曲线平滑淡出而非突兀消失。 */
    private static Consumer<LodestoneWorldParticle> createFormationGuard(final DemoCraftingBlockEntity table) {
        return particle -> {
            if (table.isRemoved() || !table.isSource() || !table.wasClientArrayFormed()) {
                final int targetLifetime = particle.getAge() + MOTE_FADE_OUT_TICKS;
                if (particle.getLifetime() > targetLifetime) {
                    particle.setLifetime(targetLifetime);
                }
            }
        };
    }

    /**
     * 在半透明方块阶段之后单次绘制所有活跃（含淡入/淡出过渡期）本源仪式阵的旋转本源法阵层与中心辉光。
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
            final BlockPos pos = entry.getKey();
            final ArrayState state = entry.getValue();
            if (!level.hasChunkAt(pos)) {
                return true;
            }
            if (now < state.lastTickTime || now - state.lastTickTime > STALE_ARRAY_TIMEOUT_TICKS) {
                state.targetFormed = false;
            } else {
                final BlockEntity be = level.getBlockEntity(pos);
                if (!(be instanceof DemoCraftingBlockEntity table)
                        || !table.isSource()
                        || table.isRemoved()
                        || !table.wasClientArrayFormed()) {
                    state.targetFormed = false;
                }
            }
            state.stepTo(now);
            return state.isFinishedFadingOut();
        });
        if (ACTIVE_ARRAYS.isEmpty()) {
            return;
        }

        final Camera camera = event.getCamera();
        final Vec3 cameraPos = camera.getPosition();
        final Frustum frustum = event.getFrustum();
        final float partialTick = event.getPartialTick();
        final List<Map.Entry<BlockPos, ArrayState>> visibleArrays = new ArrayList<>(ACTIVE_ARRAYS.size());
        for (final Map.Entry<BlockPos, ArrayState> entry : ACTIVE_ARRAYS.entrySet()) {
            if (entry.getValue().easedFade(partialTick) <= 0.001f) {
                continue;
            }
            final Vec3 center = SourceRitualArrayMultiblock.crownCenter(entry.getKey());
            if (isArrayVisible(center, cameraPos, frustum)) {
                visibleArrays.add(entry);
            }
        }
        if (visibleArrays.isEmpty()) {
            return;
        }

        final double baseTime = (double) now + (double) partialTick;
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
            // 第一批：多层旋转本源螺旋法阵（由下到上固定绘制，无深度写冲突与共面闪烁）
            RenderSystem.setShaderTexture(0, SOURCE_VORTEX_TEXTURE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            for (final Map.Entry<BlockPos, ArrayState> entry : visibleArrays) {
                final BlockPos tablePos = entry.getKey();
                final float fade = entry.getValue().easedFade(partialTick);
                final Vec3 center = SourceRitualArrayMultiblock.crownCenter(tablePos);
                final double time = baseTime + (Math.floorMod(tablePos.hashCode(), 360) * 0.25d);
                emitVortexPlanes(buffer, poseMatrix, normalMatrix, center, cameraPos, time, fade);
            }
            tesselator.end();

            // 第二批：中心呼吸本源核心光晕（朝向相机公告板）
            RenderSystem.setShaderTexture(0, SOURCE_CORE_TEXTURE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            final Quaternionf cameraRotation = camera.rotation();
            for (final Map.Entry<BlockPos, ArrayState> entry : visibleArrays) {
                final BlockPos tablePos = entry.getKey();
                final float fade = entry.getValue().easedFade(partialTick);
                final Vec3 center = SourceRitualArrayMultiblock.crownCenter(tablePos);
                final double time = baseTime + (Math.floorMod(tablePos.hashCode(), 360) * 0.25d);
                emitCoreGlowBillboard(buffer, poseMatrix, normalMatrix, center, cameraPos, cameraRotation, time, fade);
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

    private static void emitVortexPlanes(final BufferBuilder buffer, final Matrix4f poseMatrix,
                                         final Matrix3f normalMatrix,
                                         final Vec3 center, final Vec3 cameraPos, final double time,
                                         final float fade) {
        final float scaleEase = Mth.lerp(fade, 0.88f, 1.0f);
        final float breathA = (1.0f + 0.025f * sinWave(time, 0.055d, 0.0d)) * scaleEase;
        final float breathB = (1.0f + 0.03f * sinWave(time, 0.055d, 1.57d)) * scaleEase;
        final float colorWaveA = 0.5f + 0.5f * sinWave(time, 0.042d, 0.0d);
        final float colorWaveB = 0.5f + 0.5f * sinWave(time, 0.050d, 2.0d);

        // 1. 下层反向慢旋内环映影（下沉 0.16 格，反向旋转增强立体层次）
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y - 0.16d - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 0.78f * breathB, wrapAngle(time, -0.018d, 0.78d),
                Mth.lerp(colorWaveB, SOURCE_R, SOURCE_GLOW_R),
                Mth.lerp(colorWaveB, SOURCE_G, SOURCE_GLOW_G),
                Mth.lerp(colorWaveB, SOURCE_B, SOURCE_GLOW_B),
                0.54f * fade);

        // 2. 主水平本源螺旋法阵（稳定旋转，深翠至本源基准色 #129A6E ↔ #22E2A2）
        final float mainSpin = wrapAngle(time, 0.024d, 0.0d);
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 1.00f * breathA, mainSpin,
                Mth.lerp(colorWaveA, SOURCE_DEEP_R, SOURCE_R),
                Mth.lerp(colorWaveA, SOURCE_DEEP_G, SOURCE_G),
                Mth.lerp(colorWaveA, SOURCE_DEEP_B, SOURCE_B),
                0.88f * fade);

        // 3. 上层同步晶光法阵罩面（微抬 0.07 格，#5CF0C0 ↔ #9AFCE0 突出外环、旋臂与星点）
        emitOrientedQuad(buffer, poseMatrix, normalMatrix,
                center.x - cameraPos.x, center.y + 0.07d - cameraPos.y, center.z - cameraPos.z,
                UP_NORMAL, BASE_RADIUS * 1.03f * breathA, mainSpin,
                Mth.lerp(colorWaveB, SOURCE_GLOW_R, SOURCE_BRIGHT_R),
                Mth.lerp(colorWaveB, SOURCE_GLOW_G, SOURCE_BRIGHT_G),
                Mth.lerp(colorWaveB, SOURCE_GLOW_B, SOURCE_BRIGHT_B),
                0.62f * fade);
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
                                              final Quaternionf cameraRotation, final double time,
                                              final float fade) {
        final float scaleEase = Mth.lerp(fade, 0.85f, 1.0f);
        final float halfSize = BASE_RADIUS * (0.24f + 0.04f * sinWave(time, 0.065d, 0.0d)) * scaleEase;
        final float alpha = (0.62f + 0.12f * sinWave(time, 0.052d, 0.0d)) * fade;
        final float spinRad = wrapAngle(time, 0.020d, 0.0d);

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
                                            final float fadeFactor,
                                            final Consumer<LodestoneWorldParticle> guardActor) {
        final RandomSource random = level.random;
        final float peakAlpha = 0.80f * fadeFactor;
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
                    .setTransparencyData(GenericParticleData.create(0.02f, peakAlpha, 0.0f)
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
