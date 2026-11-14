// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * 本源吸收粒子：从半径约 1.5 格的位置向富集盆池心汇聚，抵达后消失。
 * 粒子由服务端发包生成（{@link SourceAbsorptionOptions} 携带目标点），
 * 因此不会在方块实体渲染器的阴影 pass 里被创建。
 *
 * <p>关键防线：**拿不到 sprite 时直接不创建粒子**（Provider 返回 null）。
 * 只把粒子标成 removed 是没用的——它在下一次 tick 清理前仍会被渲染，
 * 而 {@code TextureSheetParticle.getU0()} 会因 sprite 为 null 直接 NPE 崩客户端。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SourceAbsorptionParticles {
    private SourceAbsorptionParticles() {
    }

    /** 只在第一次失败时打一条告警，避免刷屏；用于确认粒子贴图是否被正确加载。 */
    private static boolean warnedAboutSprite;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    @SubscribeEvent
    public static void registerProviders(final RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.SOURCE_ABSORPTION.get(),
                sprites -> (options, level, x, y, z, vx, vy, vz) -> {
                    final AbsorbParticle particle = new AbsorbParticle(level, x, y, z,
                            options.targetX(), options.targetY(), options.targetZ(), sprites);
                    if (!particle.hasSprite()) {
                        if (!warnedAboutSprite) {
                            warnedAboutSprite = true;
                            LOGGER.warn("source_absorption particle has no sprite; "
                                    + "check assets/thekerllos/particles/source_absorption_particle.json");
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
        private boolean spriteReady;

        private AbsorbParticle(final ClientLevel level, final double x, final double y, final double z,
                              final double targetX, final double targetY, final double targetZ,
                              final SpriteSet sprites) {
            super(level, x, y, z, 0.0d, 0.0d, 0.0d);
            this.targetX = targetX;
            this.targetY = targetY;
            this.targetZ = targetZ;
            this.gravity = 0.0f;
            this.friction = 0.98f;
            this.hasPhysics = false;
            this.lifetime = 40;
            // 尺寸 0.0875~0.125（在 0.07~0.10 基础上放大 25%）。
            this.quadSize = 0.0875f + this.random.nextFloat() * 0.0375f;
            this.setColor(0.55f, 1.0f, 0.85f);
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
            if (dist < 0.12d) {
                remove();
                return;
            }
            final double pull = 0.012d + 0.03d * (1.0d - Math.min(1.0d, dist / 1.6d));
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
