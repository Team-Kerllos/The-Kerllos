// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidSacrificeCircleMultiblock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import team.lodestar.lodestone.registry.common.particle.LodestoneParticleRegistry;
import team.lodestar.lodestone.systems.easing.Easing;
import team.lodestar.lodestone.systems.particle.SimpleParticleOptions;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.data.GenericParticleData;
import team.lodestar.lodestone.systems.particle.data.color.ColorParticleData;
import team.lodestar.lodestone.systems.particle.data.spin.SpinParticleData;
import team.lodestar.lodestone.systems.particle.world.LodestoneWorldParticle;
import team.lodestar.lodestone.systems.particle.world.behaviors.components.DirectionalBehaviorComponent;

import java.util.function.Consumer;

/**
 * 虚无献祭法阵（{@link VoidSacrificeCircleMultiblock}）成型时的 Lodestone 立体旋涡粒子效果。
 *
 * <p>仅在客户端加载与调用：当结构成型时在结构顶部上方 6 格处（{@code y + 1.0 + 6.0}）
 * 持续生成半径 3.0 格的虚无基准色（{@code #000080} → {@code #5E6FC9}）多层交错旋涡与环绕光点，
 * 多方块结构被破坏后立即停止生成并清理在场旋涡粒子。</p>
 */
public final class VoidSacrificeCircleClientEffects {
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

    private static final long CIRCLE_CHECK_INTERVAL_TICKS = 5L;
    private static final long SPIRAL_SPAWN_INTERVAL_TICKS = 20L;
    private static final long MOTE_SPAWN_INTERVAL_TICKS = 5L;
    private static final int SPIRAL_LIFETIME_TICKS = 80;
    private static final float BASE_RADIUS = VoidSacrificeCircleMultiblock.PARTICLE_RADIUS;
    /** 粒子渲染上限距离（格），与物理脉冲可见距离对齐并防止远距离无谓生成。 */
    private static final double MAX_EFFECT_DISTANCE_SQR = 64.0d * 64.0d;
    /** 双面主旋涡微距错开量，使用原版 PARTICLE_SHEET_TRANSLUCENT 背面剔除时上下皆可见且无 z-fighting。 */
    private static final double MAIN_PLANE_DOUBLE_SIDED_OFFSET = 0.004d;

    private static final Vec3 UP_NORMAL = new Vec3(0.0d, 1.0d, 0.0d);
    private static final Vec3 DOWN_NORMAL = new Vec3(0.0d, -1.0d, 0.0d);
    private static final Vec3 TILTED_NORMAL_A = new Vec3(0.24d, 0.94d, 0.24d).normalize();
    private static final Vec3 TILTED_NORMAL_B = new Vec3(-0.24d, 0.94d, -0.24d).normalize();

    /**
     * 直接走原版 ParticleEngine 管线的双面加色渲染类型（非 {@code LodestoneWorldParticleRenderType}）：
     * 避免 Lodestone 在 Oculus 开启且 {@code buffer_particles=true} 时因 {@code MATRIX4F==null} 导致粒子丢失，
     * 也避免在 {@code AFTER_LEVEL} 阶段触发延迟渲染从而干扰手持物品深度缓冲。
     * 主半透明底盘改用原版 {@link ParticleRenderType#PARTICLE_SHEET_TRANSLUCENT}，确保固定排在所有自定义加色渲染类型之前，
     * 消除 JVM 间因 identityHashCode 导致的渲染顺序不确定性。
     */
    private static final ParticleRenderType VOID_ADDITIVE_NO_CULL = new ParticleRenderType() {
        @Override
        public void begin(final BufferBuilder buffer, final TextureManager textureManager) {
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public void end(final Tesselator tesselator) {
            tesselator.end();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }

        @Override
        public String toString() {
            return "THEKERLLOS_VOID_ADDITIVE_NO_CULL";
        }
    };

    private VoidSacrificeCircleClientEffects() {
    }

    /**
     * 每刻由 {@link VoidSacrificeAltarBlockEntity#clientTick} 调用（已隔离在客户端）。
     * 按 5 刻节流复检结构成型状态并缓存在方块实体中，检测到未成型→成型转换时立即触发首轮旋涡，破坏后及时清理。
     */
    public static void tick(final Level level, final BlockPos altarPos, final VoidSacrificeAltarBlockEntity altar) {
        if (!level.isClientSide) {
            return;
        }
        final long gameTime = level.getGameTime();
        final boolean wasFormed = altar.wasClientCircleFormed();
        final long lastCheck = altar.getClientLastCircleCheckTick();
        final boolean formed;
        if (lastCheck == Long.MIN_VALUE
                || gameTime < lastCheck
                || gameTime - lastCheck >= CIRCLE_CHECK_INTERVAL_TICKS) {
            formed = VoidSacrificeCircleMultiblock.shouldEmitCrownParticles(level, altarPos);
            altar.setClientCircleWasFormed(formed);
            altar.setClientLastCircleCheckTick(gameTime);
        } else {
            formed = wasFormed;
        }
        if (!formed) {
            return;
        }
        final boolean justFormed = !wasFormed;

        final Minecraft mc = Minecraft.getInstance();
        final ParticleStatus particleStatus = mc.options.particles().get();
        if (particleStatus == ParticleStatus.MINIMAL) {
            return;
        }
        final Vec3 center = VoidSacrificeCircleMultiblock.crownCenter(altarPos);
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(center) > MAX_EFFECT_DISTANCE_SQR) {
            return;
        }

        final long phase = Math.floorMod(altarPos.hashCode(), SPIRAL_SPAWN_INTERVAL_TICKS);
        final boolean spawnSpirals = justFormed || Math.floorMod(gameTime + phase, SPIRAL_SPAWN_INTERVAL_TICKS) == 0L;
        final long motePhase = Math.floorMod(altarPos.hashCode(), MOTE_SPAWN_INTERVAL_TICKS);
        final boolean spawnMotes = justFormed || Math.floorMod(gameTime + motePhase, MOTE_SPAWN_INTERVAL_TICKS) == 0L;
        if (!spawnSpirals && !spawnMotes) {
            return;
        }

        final Consumer<LodestoneWorldParticle> guardActor = createFormationGuard(altar);
        if (spawnSpirals) {
            spawnSpiralLayers(level, center, gameTime, guardActor);
            spawnCoreGlow(level, center, guardActor);
        }
        if (spawnMotes) {
            final int moteCount = particleStatus == ParticleStatus.DECREASED ? 1 : 2;
            spawnVolumetricMotes(level, center, moteCount, guardActor);
        }
    }

    /** O(1) 守卫：直接读取献祭台方块实体缓存的成型标记，避免在场粒子重复做多方块区块查询。 */
    private static Consumer<LodestoneWorldParticle> createFormationGuard(final VoidSacrificeAltarBlockEntity altar) {
        return particle -> {
            if (altar.isRemoved() || !altar.wasClientCircleFormed()) {
                particle.remove();
            }
        };
    }

    private static void spawnSpiralLayers(final Level level, final Vec3 center, final long gameTime,
                                          final Consumer<LodestoneWorldParticle> guardActor) {
        // 1. 主虚无基准旋涡（原版 PARTICLE_SHEET_TRANSLUCENT 双面对贴，固定先于加色层绘制且上下皆可见）
        final float mainSpinSpeed = 0.028f;
        final float mainPhaseOffset = (float) ((gameTime * mainSpinSpeed) % (Math.PI * 2.0d));
        spawnSpiralPlane(level, center.x, center.y + MAIN_PLANE_DOUBLE_SIDED_OFFSET, center.z,
                UP_NORMAL, ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT,
                BASE_RADIUS * 0.96f, BASE_RADIUS * 1.02f, BASE_RADIUS * 0.96f,
                0.86f, mainSpinSpeed, mainPhaseOffset,
                VOID_R, VOID_G, VOID_B, VOID_MID_R, VOID_MID_G, VOID_MID_B, guardActor);
        spawnSpiralPlane(level, center.x, center.y - MAIN_PLANE_DOUBLE_SIDED_OFFSET, center.z,
                DOWN_NORMAL, ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT,
                BASE_RADIUS * 0.96f, BASE_RADIUS * 1.02f, BASE_RADIUS * 0.96f,
                0.86f, -mainSpinSpeed, -mainPhaseOffset,
                VOID_R, VOID_G, VOID_B, VOID_MID_R, VOID_MID_G, VOID_MID_B, guardActor);

        // 2. 双层错位立体加色发光旋涡（按基准半径缩放上下错位与反向倾角交错，产生明显 3D 体积与视差）
        final float tiltSpinSpeed = 0.024f;
        final double tiltOffsetY = BASE_RADIUS * 0.10d;
        final float tiltPhaseA = (float) ((gameTime * tiltSpinSpeed) % (Math.PI * 2.0d));
        spawnSpiralPlane(level, center.x, center.y + tiltOffsetY, center.z,
                TILTED_NORMAL_A, VOID_ADDITIVE_NO_CULL,
                BASE_RADIUS * 0.94f, BASE_RADIUS * 1.00f, BASE_RADIUS * 0.94f,
                0.62f, tiltSpinSpeed, tiltPhaseA,
                VOID_R, VOID_G, VOID_B, VOID_GLOW_R, VOID_GLOW_G, VOID_GLOW_B, guardActor);

        final float tiltPhaseB = (float) ((-gameTime * tiltSpinSpeed + 1.05d) % (Math.PI * 2.0d));
        spawnSpiralPlane(level, center.x, center.y - tiltOffsetY, center.z,
                TILTED_NORMAL_B, VOID_ADDITIVE_NO_CULL,
                BASE_RADIUS * 0.90f, BASE_RADIUS * 0.98f, BASE_RADIUS * 0.90f,
                0.56f, -tiltSpinSpeed, tiltPhaseB,
                VOID_R, VOID_G, VOID_B, VOID_BRIGHT_R, VOID_BRIGHT_G, VOID_BRIGHT_B, guardActor);

        // 3. 进动大倾角外环光晕（确保平视/远观角度仍见饱满 3D 立体弧面）
        final double precessAngle = gameTime * 0.032d;
        final Vec3 haloNormal = new Vec3(
                Math.cos(precessAngle) * 0.55d,
                0.78d,
                Math.sin(precessAngle) * 0.55d).normalize();
        spawnSpiralPlane(level, center.x, center.y, center.z,
                haloNormal, VOID_ADDITIVE_NO_CULL,
                BASE_RADIUS * 0.74f, BASE_RADIUS * 0.84f, BASE_RADIUS * 0.74f,
                0.42f, 0.036f, (float) ((gameTime * 0.036d) % (Math.PI * 2.0d)),
                VOID_MID_R, VOID_MID_G, VOID_MID_B, VOID_BRIGHT_R, VOID_BRIGHT_G, VOID_BRIGHT_B, guardActor);
    }

    private static void spawnSpiralPlane(final Level level,
                                         final double x, final double y, final double z,
                                         final Vec3 normal,
                                         final ParticleRenderType renderType,
                                         final float scaleStart, final float scaleMid, final float scaleEnd,
                                         final float peakAlpha,
                                         final float spinSpeed, final float spinOffset,
                                         final float r1, final float g1, final float b1,
                                         final float r2, final float g2, final float b2,
                                         final Consumer<LodestoneWorldParticle> guardActor) {
        WorldParticleBuilder.create(TheKerllos.VOID_CIRCLE_SPIRAL)
                .setBehavior(new DirectionalBehaviorComponent(normal))
                .setRenderType(renderType)
                .setSpritePicker(SimpleParticleOptions.ParticleSpritePicker.FIRST_INDEX)
                .setDiscardFunction(SimpleParticleOptions.ParticleDiscardFunctionType.ENDING_CURVE_INVISIBLE)
                .setScaleData(GenericParticleData.create(scaleStart, scaleMid, scaleEnd)
                        .setEasing(Easing.SINE_IN_OUT, Easing.SINE_IN_OUT)
                        .build())
                .setTransparencyData(GenericParticleData.create(0.02f, peakAlpha, 0.0f)
                        .setEasing(Easing.SINE_IN_OUT, Easing.SINE_IN_OUT)
                        .build())
                .setColorData(ColorParticleData.create(r1, g1, b1, r2, g2, b2)
                        .setCoefficient(1.35f)
                        .setEasing(Easing.SINE_IN_OUT)
                        .build())
                .setSpinData(SpinParticleData.create(spinSpeed)
                        .setSpinOffset(spinOffset)
                        .build())
                .setLifetime(SPIRAL_LIFETIME_TICKS)
                .setFullBrightLighting()
                .enableNoClip()
                .disableCull()
                .enableForcedSpawn()
                .addTickActor(guardActor)
                .spawn(level, x, y, z);
    }

    private static void spawnCoreGlow(final Level level, final Vec3 center,
                                      final Consumer<LodestoneWorldParticle> guardActor) {
        WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                .setRenderType(VOID_ADDITIVE_NO_CULL)
                .setDiscardFunction(SimpleParticleOptions.ParticleDiscardFunctionType.ENDING_CURVE_INVISIBLE)
                .setScaleData(GenericParticleData.create(BASE_RADIUS * 0.28f, BASE_RADIUS * 0.43f, BASE_RADIUS * 0.27f)
                        .setEasing(Easing.SINE_IN_OUT, Easing.SINE_IN_OUT)
                        .build())
                .setTransparencyData(GenericParticleData.create(0.02f, 0.48f, 0.0f)
                        .setEasing(Easing.SINE_IN_OUT, Easing.SINE_IN_OUT)
                        .build())
                .setColorData(ColorParticleData.create(VOID_R, VOID_G, VOID_B, VOID_GLOW_R, VOID_GLOW_G, VOID_GLOW_B)
                        .setEasing(Easing.SINE_IN_OUT)
                        .build())
                .setSpinData(SpinParticleData.create(0.018f).build())
                .setLifetime(65)
                .setFullBrightLighting()
                .enableNoClip()
                .disableCull()
                .enableForcedSpawn()
                .addTickActor(guardActor)
                .spawn(level, center.x, center.y, center.z);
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

            final boolean useTwinkle = i == 0;
            final WorldParticleBuilder builder = useTwinkle
                    ? WorldParticleBuilder.create(LodestoneParticleRegistry.TWINKLE_PARTICLE)
                    : WorldParticleBuilder.create(TheKerllos.VOID_CIRCLE_SPIRAL)
                    .setSpritePicker(SimpleParticleOptions.ParticleSpritePicker.FIRST_INDEX);

            builder.setRenderType(VOID_ADDITIVE_NO_CULL)
                    .setDiscardFunction(SimpleParticleOptions.ParticleDiscardFunctionType.ENDING_CURVE_INVISIBLE)
                    .setScaleData(GenericParticleData.create(0.12f, useTwinkle ? 0.22f : 0.34f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.SINE_IN)
                            .build())
                    .setTransparencyData(GenericParticleData.create(0.02f, 0.72f, 0.0f)
                            .setEasing(Easing.SINE_OUT, Easing.SINE_IN)
                            .build())
                    .setColorData(ColorParticleData.create(
                                    VOID_R, VOID_G, VOID_B,
                                    VOID_BRIGHT_R, VOID_BRIGHT_G, VOID_BRIGHT_B)
                            .setEasing(Easing.SINE_IN_OUT)
                            .build())
                    .setSpinData(SpinParticleData.create(useTwinkle ? 0.050f : 0.042f)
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
}
