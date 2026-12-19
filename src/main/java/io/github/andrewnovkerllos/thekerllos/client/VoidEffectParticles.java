// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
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
    private static final int GROUND_PARTICLE_TICKS = 6;
    private static final double GROUND_HEIGHT = 0.032;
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
        event.registerSpriteSet(TheKerllos.ANNIHILATION_GROUND_PARTICLE.get(),
                sprites -> (type, level, x, y, z, entityId, vy, vz) -> {
                    if (!(level.getEntity((int) entityId) instanceof LivingEntity target)) {
                        return null;
                    }
                    var sprite = sprites.get(0, 1);
                    return sprite == null ? null : new AnnihilationGroundParticle(level, x, y, z, sprite, target);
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
        var annihilation = entity.getEffect(VoidEffects.ANNIHILATION.get());
        if (annihilation != null && entity.tickCount % GROUND_PARTICLE_TICKS == 0) {
            Minecraft.getInstance().particleEngine.createParticle(TheKerllos.ANNIHILATION_GROUND_PARTICLE.get(),
                    entity.getX(), entity.getY() + GROUND_HEIGHT, entity.getZ(), entity.getId(), 0, 0);
        }
        if (shouldEmit(entity, annihilation)) {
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

    private static final class AnnihilationGroundParticle extends TextureSheetParticle {
        private static final float ROTATION_DEGREES_PER_TICK = 1.95F;
        private static final float VISIBLE_RADIUS = 0.8F;
        // 32 像素贴图中旋涡横向实际占 26 像素，按透明留边补偿绘制尺寸。
        private static final float QUAD_RADIUS = VISIBLE_RADIUS * 16.0F / 13.0F;
        private final LivingEntity target;

        private AnnihilationGroundParticle(ClientLevel level, double x, double y, double z,
                                           TextureAtlasSprite sprite,
                                           LivingEntity target) {
            super(level, x, y, z);
            this.target = target;
            hasPhysics = false;
            lifetime = GROUND_PARTICLE_TICKS;
            setSprite(sprite);
        }

        @Override
        public void tick() {
            if (++age >= lifetime || !target.isAlive() || target.isRemoved()
                    || !target.hasEffect(VoidEffects.ANNIHILATION.get())) {
                remove();
                return;
            }
            setPos(target.getX(), target.getY() + GROUND_HEIGHT, target.getZ());
        }

        @Override
        public void render(VertexConsumer consumer, Camera camera, float partialTick) {
            Vec3 view = camera.getPosition();
            float centerX = (float) (Mth.lerp(partialTick, target.xOld, target.getX()) - view.x);
            float centerY = (float) (Mth.lerp(partialTick, target.yOld, target.getY()) - view.y + GROUND_HEIGHT);
            float centerZ = (float) (Mth.lerp(partialTick, target.zOld, target.getZ()) - view.z);
            float rotation = ((target.tickCount + partialTick) * ROTATION_DEGREES_PER_TICK % 360.0F)
                    * Mth.DEG_TO_RAD;
            float cos = Mth.cos(rotation) * QUAD_RADIUS;
            float sin = Mth.sin(rotation) * QUAD_RADIUS;

            vertex(consumer, centerX - cos + sin, centerY, centerZ + sin + cos, getU0(), getV1());
            vertex(consumer, centerX + cos + sin, centerY, centerZ - sin + cos, getU1(), getV1());
            vertex(consumer, centerX + cos - sin, centerY, centerZ - sin - cos, getU1(), getV0());
            vertex(consumer, centerX - cos - sin, centerY, centerZ + sin - cos, getU0(), getV0());
        }

        private static void vertex(VertexConsumer buffer, float x, float y, float z, float u, float v) {
            buffer.vertex(x, y, z).uv(u, v).color(1.0F, 1.0F, 1.0F, 1.0F)
                    .uv2(LightTexture.FULL_BRIGHT).endVertex();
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
