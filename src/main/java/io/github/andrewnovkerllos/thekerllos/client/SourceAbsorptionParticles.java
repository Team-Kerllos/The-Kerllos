// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import team.lodestar.lodestone.registry.common.particle.LodestoneParticleRegistry;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.data.GenericParticleData;
import team.lodestar.lodestone.systems.particle.data.color.ColorParticleData;
import team.lodestar.lodestone.systems.particle.data.spin.SpinParticleData;

/**
 * 本源吸收粒子：从半径约 1.5 格的位置向富集池池心汇聚，抵达后消失。
 * 粒子由服务端发包生成（{@link SourceAbsorptionOptions} 携带目标点），
 * 因此不会在方块实体渲染器的阴影 pass 里被创建。
 *
 * <p>关键防线：**拿不到 sprite 时直接不创建粒子**（Provider 返回 null）。
 * 只把粒子标成 removed 是没用的——它在下一次 tick 清理前仍会被渲染，
 * 而 {@code TextureSheetParticle.getU0()} 会因 sprite 为 null 直接 NPE 崩客户端。</p>
 */
public final class SourceAbsorptionParticles {
    private SourceAbsorptionParticles() {
    }

    /** 只在第一次失败时打一条告警，避免刷屏；用于确认粒子贴图是否被正确加载。 */
    private static boolean warnedAboutSprite;
    private static boolean warnedAboutVoidSprite;
    private static boolean warnedAboutRedglowSprite;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /** 池口上方同时绽开一圈低飞星芒和一束向上迸射的亮星。 */
    private static void spawnConversionBurst(final ClientLevel level, final double x, final double y, final double z) {
        final var random = level.getRandom();
        final double phase = random.nextDouble() * Math.PI * 2.0;
        for (int i = 0; i < 24; i++) {
            final boolean rising = i % 3 == 0;
            final double angle = phase + i * Math.PI / 12.0 + random.nextDouble() * 0.12;
            final double speed = (rising ? 0.04 : 0.11) + random.nextDouble() * 0.055;
            final double lift = (rising ? 0.14 : 0.015) + random.nextDouble() * 0.055;
            WorldParticleBuilder.create(LodestoneParticleRegistry.SPARKLE_PARTICLE)
                    .setRenderType(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT)
                    .setColorData(ColorParticleData.create(0.78f, 1.0f, 0.90f,
                            34.0f / 255, 226.0f / 255, 162.0f / 255).build())
                    .setScaleData(GenericParticleData.create(rising ? 0.28f : 0.20f, 0.0f).build())
                    .setTransparencyData(GenericParticleData.create(1.0f, 0.92f, 0.0f).build())
                    .setSpinData(SpinParticleData.create(0.12f).randomSpinOffset(random).build())
                    .setMotion(Math.cos(angle) * speed, lift, Math.sin(angle) * speed)
                    .setFrictionStrength(0.90f)
                    .setLifetime(12 + random.nextInt(7))
                    .setFullBrightLighting()
                    .enableNoClip()
                    .spawn(level, x, y, z);
        }
    }

    /** 由 {@code TheKerllos.ClientModEvents} 统一调用，保持单一注册路径。 */
    public static void registerProviders(final RegisterParticleProvidersEvent event) {
        event.registerSpecial(TheKerllos.SOURCE_CONVERSION_BURST.get(), (options, level, x, y, z, vx, vy, vz) -> {
            spawnConversionBurst(level, x, y, z);
            return null; // 信号本身不绘制，星芒由 Lodestone 管理。
        });
        event.registerSpriteSet(TheKerllos.SOURCE_ABSORPTION.get(),
                sprites -> (options, level, x, y, z, vx, vy, vz) -> {
                    final AbsorbParticle particle = new AbsorbParticle(level, x, y, z,
                            options.targetX(), options.targetY(), options.targetZ(),
                            40, 0.98f, 0.012d, 0.03d, 0.55f, 1.0f, 0.85f, 1.0f, false, sprites);
                    if (!particle.hasSprite()) {
                        if (!warnedAboutSprite) {
                            warnedAboutSprite = true;
                            LOGGER.warn("source_absorption particle has no sprite; "
                                    + "check assets/thekerllos/particles/source_absorption.json");
                        }
                        return null;
                    }
                    return particle;
                });
        event.registerSpriteSet(TheKerllos.VOID_ABSORPTION.get(),
                sprites -> (options, level, x, y, z, vx, vy, vz) -> {
                    // 与本源吸收粒子保持同一汇聚机制，颜色采用虚无主题色，牵引速度放慢且寿命拉长；支持按参数缩放尺寸。
                    final AbsorbParticle particle = new AbsorbParticle(level, x, y, z,
                            options.targetX(), options.targetY(), options.targetZ(),
                            90, 0.96f, 0.0045d, 0.011d, 0.85f, 0.90f, 1.0f, options.scale(), false, sprites);
                    if (!particle.hasSprite()) {
                        if (!warnedAboutVoidSprite) {
                            warnedAboutVoidSprite = true;
                            LOGGER.warn("void_absorption particle has no sprite; "
                                    + "check assets/thekerllos/particles/void_absorption.json");
                        }
                        return null;
                    }
                    return particle;
                });
        event.registerSpriteSet(TheKerllos.REDGLOW_CRYSTALLIZATION.get(),
                sprites -> (options, level, x, y, z, vx, vy, vz) -> {
                    final double angle = level.random.nextDouble() * Math.PI * 2.0d;
                    final double radius = 0.30d + level.random.nextDouble() * 0.55d;
                    // 荧红结晶粒子寿命较短（35 刻），清零初速度避免原版 7 参构造器随机外弹导致绝大多数粒子来不及汇聚。
                    final AbsorbParticle particle = new AbsorbParticle(level,
                            x + Math.cos(angle) * radius, y + 0.12d + level.random.nextDouble() * 0.6d,
                            z + Math.sin(angle) * radius, x, y, z,
                            35, 0.96f, 0.006d, 0.018d, 1.0f, 1.0f, 1.0f, 1.35f, true, sprites);
                    if (!particle.hasSprite()) {
                        if (!warnedAboutRedglowSprite) {
                            warnedAboutRedglowSprite = true;
                            LOGGER.warn("redglow_crystallization particle has no sprite; "
                                    + "check assets/thekerllos/particles/redglow_crystallization.json");
                        }
                        return null;
                    }
                    return particle;
                });
    }

    /** 单个向目标点汇聚的粒子。 */
    private static final class AbsorbParticle extends TextureSheetParticle {
        private final double targetX;
        private final double targetY;
        private final double targetZ;
        private final double pullBase;
        private final double pullScale;
        private boolean spriteReady;

        private AbsorbParticle(final ClientLevel level, final double x, final double y, final double z,
                              final double targetX, final double targetY, final double targetZ,
                              final int maxLifetime, final float friction,
                              final double pullBase, final double pullScale,
                              final float red, final float green, final float blue,
                              final float sizeScale, final boolean zeroInitialVelocity, final SpriteSet sprites) {
            super(level, x, y, z, 0.0d, 0.0d, 0.0d);
            if (zeroInitialVelocity) {
                this.xd = 0.0d;
                this.yd = 0.0d;
                this.zd = 0.0d;
            }
            this.targetX = targetX;
            this.targetY = targetY;
            this.targetZ = targetZ;
            this.pullBase = pullBase;
            this.pullScale = pullScale;
            this.gravity = 0.0f;
            this.friction = friction;
            this.hasPhysics = false;
            this.lifetime = maxLifetime;
            // 基础尺寸 0.0875~0.125，按调用方 scale 倍率缩放（线性轨迹略放大）。
            this.quadSize = (0.0875f + this.random.nextFloat() * 0.0375f) * sizeScale;
            this.setColor(red, green, blue);
            try {
                this.pickSprite(sprites);
                this.spriteReady = this.sprite != null;
            } catch (final RuntimeException e) {
                this.spriteReady = false;
            }
        }

        boolean hasSprite() {
            return this.spriteReady;
        }

        @Override
        public void tick() {
            if (!this.spriteReady) {
                remove();
                return;
            }
            super.tick();
            final double dx = this.targetX - this.x;
            final double dy = this.targetY - this.y;
            final double dz = this.targetZ - this.z;
            final double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (!Double.isFinite(dist) || dist < 0.12d) {
                remove();
                return;
            }
            final double pull = this.pullBase + this.pullScale * (1.0d - Math.min(1.0d, dist / 1.6d));
            this.xd += dx / dist * pull;
            this.yd += dy / dist * pull;
            this.zd += dz / dist * pull;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
