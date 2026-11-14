// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 本源吸收粒子：从半径约 1.5 格的随机位置向富集盆池心汇聚，抵达后消失。
 * 目标点用速度参数 (vx,vy,vz) 传进来（这三个参数本来就是 double 透传），
 * 因此不需要自定义 ParticleOptions/Codec。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SourceAbsorptionParticles {
    private SourceAbsorptionParticles() {
    }

    @SubscribeEvent
    public static void registerProviders(final RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.SOURCE_ABSORPTION.get(),
                sprites -> (type, level, x, y, z, vx, vy, vz) ->
                        new AbsorbParticle(level, x, y, z, vx, vy, vz, sprites));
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
            this.pickSprite(sprites);
            this.setColor(0.55f, 1.0f, 0.85f);
        }

        @Override
        public void tick() {
            super.tick();
            final double dx = this.targetX - this.x;
            final double dy = this.targetY - this.y;
            final double dz = this.targetZ - this.z;
            final double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 0.12d) {
                remove();
                return;
            }
            // 越接近池心吸得越快，形成"被吸进去"的加速感。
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
