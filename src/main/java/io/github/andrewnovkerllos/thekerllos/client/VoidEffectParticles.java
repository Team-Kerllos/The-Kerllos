// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.effect.VoidEffects;
import net.minecraft.client.particle.SpellParticle;
import net.minecraft.core.particles.ParticleOptions;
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
    private static final int ANNIHILATION_COLOR = 0x5E6FC9;

    private VoidEffectParticles() {
    }

    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(TheKerllos.ANNIHILATION_PARTICLE.get(), sprites -> {
            var provider = new SpellParticle.MobProvider(sprites);
            return (type, level, x, y, z, red, green, blue) -> {
                var particle = provider.createParticle(type, level, x, y, z, red, green, blue);
                return particle == null ? null : particle.scale(0.52F);
            };
        });
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide || !entity.isAlive()) {
            return;
        }
        emit(entity, entity.getEffect(VoidEffects.VOID_MARK.get()), ParticleTypes.ENTITY_EFFECT,
                VoidEffects.VOID_COLOR);
        emit(entity, entity.getEffect(VoidEffects.ANNIHILATION.get()), TheKerllos.ANNIHILATION_PARTICLE.get(),
                ANNIHILATION_COLOR);
    }

    private static void emit(LivingEntity entity, MobEffectInstance effect, ParticleOptions particle, int color) {
        if (effect == null) {
            return;
        }
        var random = entity.getRandom();
        if (!(entity.isInvisible() ? random.nextInt(15) == 0 : random.nextBoolean())
                || (effect.isAmbient() && random.nextInt(5) != 0)) {
            return;
        }
        entity.level().addParticle(particle, entity.getRandomX(0.5), entity.getRandomY(), entity.getRandomZ(0.5),
                (color >> 16 & 255) / 255.0, (color >> 8 & 255) / 255.0, (color & 255) / 255.0);
    }
}
