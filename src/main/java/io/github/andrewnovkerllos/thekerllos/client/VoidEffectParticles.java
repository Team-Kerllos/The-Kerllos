// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class VoidEffectParticles {
    private static final int MARK_PARTICLE_TICKS = 5;
    private static final double MARK_HEIGHT = 0.42;

    private VoidEffectParticles() {
    }

    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.ANNIHILATION_PARTICLE.get(),
                sprites -> (type, level, x, y, z, vx, vy, vz) -> {
                    var spark = new FullBrightParticle(level, x, y, z, sprites);
                    spark.drift();
                    return spark;
                });
        event.registerSpriteSet(TheKerllos.ANNIHILATION_BURST_PARTICLE.get(),
                sprites -> (type, level, x, y, z, vx, vy, vz) -> {
                    var spark = new FullBrightParticle(level, x, y, z, sprites);
                    spark.burst(vx, vy, vz);
                    return spark;
                });
        event.registerSpriteSet(TheKerllos.VOID_MARK_PARTICLE.get(),
                sprites -> (type, level, x, y, z, entityId, vy, vz) ->
                        level.getEntity((int) entityId) instanceof LivingEntity target
                                ? new MarkParticle(level, x, y, z, sprites, target)
                                : null);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide || !entity.isAlive()) {
            return;
        }
        if (entity.hasEffect(VoidEffects.VOID_MARK.get())) {
            if (entity.tickCount % MARK_PARTICLE_TICKS == 0) {
                Minecraft.getInstance().particleEngine.createParticle(TheKerllos.VOID_MARK_PARTICLE.get(),
                        entity.getX(), entity.getBoundingBox().maxY + MARK_HEIGHT, entity.getZ(), entity.getId(), 0, 0);
            }
            if (shouldEmit(entity, entity.getEffect(VoidEffects.VOID_MARK.get()))) {
                entity.level().addParticle(ParticleTypes.ENTITY_EFFECT, entity.getRandomX(0.5), entity.getRandomY(),
                        entity.getRandomZ(0.5), 0, 0, (VoidEffects.VOID_COLOR & 255) / 255.0);
            }
        }
        if (shouldEmit(entity, entity.getEffect(VoidEffects.ANNIHILATION.get()))) {
            entity.level().addParticle(TheKerllos.ANNIHILATION_PARTICLE.get(), entity.getRandomX(0.5),
                    entity.getRandomY(), entity.getRandomZ(0.5), 0, 0, 0);
        }
    }

    private static boolean shouldEmit(LivingEntity entity, MobEffectInstance effect) {
        if (effect == null) {
            return false;
        }
        var random = entity.getRandom();
        return (entity.isInvisible() ? random.nextInt(15) == 0 : random.nextBoolean())
                && (!effect.isAmbient() || random.nextInt(5) == 0);
    }

    private static class FullBrightParticle extends TextureSheetParticle {
        private FullBrightParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
            super(level, x, y, z);
            hasPhysics = false;
            pickSprite(sprites);
        }

        private void drift() {
            // 保留药水粒子的上飘方向，加快湮灭火花的升腾和消散。
            xd = random.nextGaussian() * 0.040;
            yd = 0.070 + random.nextDouble() * 0.055;
            zd = random.nextGaussian() * 0.040;
            gravity = -0.22F;
            friction = 0.96F;
            lifetime = 10 + random.nextInt(12);
            quadSize = 0.17F;
        }

        private void burst(double vx, double vy, double vz) {
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = 0.08F;
            friction = 0.91F;
            lifetime = 11 + random.nextInt(12);
            quadSize = 0.22F + random.nextFloat() * 0.11F;
        }

        @Override
        public void tick() {
            super.tick();
            setAlpha(Math.min(1.0F, (lifetime - age) / 7.0F));
        }

        @Override
        protected int getLightColor(float partialTick) {
            return LightTexture.FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    private static final class MarkParticle extends FullBrightParticle {
        private final LivingEntity target;

        private MarkParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, LivingEntity target) {
            super(level, x, y, z, sprites);
            this.target = target;
            lifetime = MARK_PARTICLE_TICKS;
            quadSize = 0.38F;
        }

        @Override
        public void tick() {
            if (++age >= lifetime || !target.isAlive() || target.isRemoved()
                    || !target.hasEffect(VoidEffects.VOID_MARK.get())) {
                remove();
                return;
            }
            xo = x;
            yo = y;
            zo = z;
            setPos(target.getX(), target.getBoundingBox().maxY + MARK_HEIGHT, target.getZ());
        }
    }
}
