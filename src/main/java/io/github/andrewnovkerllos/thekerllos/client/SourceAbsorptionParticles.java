// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.particle.SourceAbsorptionOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 本源吸收粒子：从半径约 1.5 格的位置向富集盆池心汇聚，抵达后消失。
 * 粒子由服务端发包生成（{@link SourceAbsorptionOptions} 携带目标点），
 * 因此不会在方块实体渲染器的阴影 pass 里被创建。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SourceAbsorptionParticles {
    private SourceAbsorptionParticles() {
    }

    @SubscribeEvent
    public static void registerProviders(final RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.SOURCE_ABSORPTION.get(),
                sprites -> (options, level, x, y, z, vx, vy, vz) ->
                        new AbsorbParticle(level, x, y, z,
                                options.targetX(), options.targetY(), options.targetZ(), sprites));
    }

    /** 单个向目标点汇聚的粒子。 */
    private static final class AbsorbParticle extends TextureSheetParticle {
        private final double targetX;
        private final double targetY;
        private final double targetZ;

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
            this.quadSize = 0.07f + this.random.nextFloat() * 0.03f;
            this.setColor(0.55f, 1.0f, 0.85f);
            try {
                this.pickSprite(sprites);
            } catch (final RuntimeException e) {
                // 图集尚未 rebuild 时 sprite 列表为空：这一颗直接作废，别把客户端带崩。
                remove();
            }
        }

        @Override
        public void tick() {
            super.tick();
            if (this.removed) {
                return;
            }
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
