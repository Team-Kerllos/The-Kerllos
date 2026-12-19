// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class VoidMarkVisuals {
    private static final int PARTICLE_LIFETIME = 5;

    private VoidMarkVisuals() {
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide && entity.isAlive()
                && entity.hasEffect(VoidEffects.VOID_MARK.get())
                && entity.tickCount % PARTICLE_LIFETIME == 0) {
            Minecraft.getInstance().particleEngine.createParticle(TheKerllos.VOID_MARK_PARTICLE.get(),
                    entity.getX(), entity.getBoundingBox().maxY + 0.40, entity.getZ(), entity.getId(), 0, 0);
        }
    }

    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.VOID_MARK_PARTICLE.get(),
                sprites -> (options, level, x, y, z, entityId, dy, dz) -> {
                    if (!(level.getEntity((int) entityId) instanceof LivingEntity target)) {
                        return null;
                    }
                    return new MarkParticle(level, target, x, y, z, sprites);
                });
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Layers {
        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                    renderer.addLayer(new VoidGlowLayer(renderer));
                }
            }
        }
    }

    private static final class VoidGlowLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private VoidGlowLayer(PlayerRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbAmount, float partialTick, float age, float yaw, float pitch) {
            if (!player.isInvisible() && player.hasEffect(VoidEffects.VOID_MARK.get())) {
                var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(player.getSkinTextureLocation()));
                getParentModel().renderToBuffer(pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        0.28F, 0.35F, 1.0F, 0.58F);
            }
        }
    }

    private static final class MarkParticle extends TextureSheetParticle {
        private final LivingEntity target;

        private MarkParticle(ClientLevel level, LivingEntity target, double x, double y, double z, SpriteSet sprites) {
            super(level, x, y, z);
            this.target = target;
            this.lifetime = PARTICLE_LIFETIME;
            this.quadSize = 0.38F;
            this.hasPhysics = false;
            this.pickSprite(sprites);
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
            setPos(target.getX(), target.getBoundingBox().maxY + 0.40, target.getZ());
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
}
