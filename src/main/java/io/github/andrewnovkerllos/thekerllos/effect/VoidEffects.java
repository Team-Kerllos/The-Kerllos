// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.effect;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.PotionColorCalculationEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class VoidEffects {
    public static final int VOID_COLOR = 0x000080;
    private static final int DRAIN_INTERVAL = 30;
    private static final String DRAIN_TICKS = "thekerllos:annihilation_drain_ticks";
    private static final ResourceKey<DamageType> ANNIHILATION_DAMAGE = ResourceKey.create(
            Registries.DAMAGE_TYPE, new ResourceLocation(TheKerllos.MODID, "annihilation"));

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, TheKerllos.MODID);
    public static final RegistryObject<MobEffect> VOID_MARK = EFFECTS.register("void_mark", VoidMark::new);
    public static final RegistryObject<MobEffect> ANNIHILATION = EFFECTS.register("annihilation", Annihilation::new);

    private VoidEffects() {
    }

    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        var entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || event.getOldEffectInstance() != null) {
            return;
        }
        var effect = event.getEffectInstance();
        if (effect.getEffect() == ANNIHILATION.get()) {
            entity.getPersistentData().remove(DRAIN_TICKS);
        }
        if (usesCustomParticles(effect.getEffect())) {
            level.getChunkSource().broadcast(entity, new ClientboundUpdateMobEffectPacket(entity.getId(), effect));
        }
    }

    @SubscribeEvent
    public static void onPotionColor(PotionColorCalculationEvent event) {
        var effects = event.getEffects();
        if (effects.stream().anyMatch(effect -> effect.isVisible() && usesCustomParticles(effect.getEffect()))) {
            var remaining = effects.stream().filter(effect -> !usesCustomParticles(effect.getEffect())).toList();
            event.setColor(remaining.isEmpty() ? 0 : PotionUtils.getColor(remaining));
            event.shouldHideParticles(remaining.stream().noneMatch(effect -> effect.isVisible() && !effect.isAmbient()));
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer viewer
                && event.getTarget() instanceof LivingEntity target) {
            sendTrackedEffect(viewer, target, VOID_MARK.get());
            sendTrackedEffect(viewer, target, ANNIHILATION.get());
        }
    }

    private static void sendTrackedEffect(net.minecraft.server.level.ServerPlayer viewer,
                                          LivingEntity target, MobEffect type) {
        var effect = target.getEffect(type);
        if (effect != null) {
            viewer.connection.send(new ClientboundUpdateMobEffectPacket(target.getId(), effect));
        }
    }

    private static boolean usesCustomParticles(MobEffect effect) {
        return effect == VOID_MARK.get() || effect == ANNIHILATION.get();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectRemoved(MobEffectEvent.Remove event) {
        var entity = event.getEntity();
        if (usesCustomParticles(event.getEffect()) && event.getEffectInstance() != null
                && entity.level() instanceof ServerLevel level) {
            syncEffectRemoved(entity, level, event.getEffect());
        }
    }

    private static void syncEffectRemoved(LivingEntity entity, ServerLevel level, MobEffect type) {
        level.getChunkSource().broadcast(entity, new ClientboundRemoveMobEffectPacket(entity.getId(), type));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        LivingEntity entity = event.getEntity();
        MobEffectInstance effect = event.getEffectInstance();
        if (!(entity.level() instanceof ServerLevel level) || effect == null) {
            return;
        }
        if (usesCustomParticles(effect.getEffect())) {
            syncEffectRemoved(entity, level, effect.getEffect());
        }
        if (effect.getEffect() != ANNIHILATION.get() || !entity.isAlive()) {
            return;
        }
        entity.getPersistentData().remove(DRAIN_TICKS);
        float fraction = 0.15F + 0.05F * effect.getAmplifier();
        // 等效果迭代结束，防止不死图腾在迭代中清理其他效果。
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (entity.isAlive() && entity.level() == level && !entity.isRemoved()
                    && entity.getEffect(ANNIHILATION.get()) != effect) {
                finishDamage(entity, level, entity.getMaxHealth() * fraction);
            }
        }));
    }

    private static void finishDamage(LivingEntity entity, ServerLevel level, float amount) {
        var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(ANNIHILATION_DAMAGE);
        float absorption = entity.getAbsorptionAmount();
        var absorptionEffect = entity.getEffect(MobEffects.ABSORPTION);
        entity.setAbsorptionAmount(0.0F);
        try {
            double x = entity.getX();
            double y = entity.getY(0.55);
            double z = entity.getZ();
            if (entity.hurt(new DamageSource(type), amount)) {
                level.sendParticles(TheKerllos.ANNIHILATION_BURST_PARTICLE.get(), x, y, z,
                        26, 0.12, 0.12, 0.12, 0.48);
                level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.85F, 1.10F);
            }
        } finally {
            if (entity.isAlive() && entity.getEffect(MobEffects.ABSORPTION) == absorptionEffect) {
                entity.setAbsorptionAmount(entity.getAbsorptionAmount() + absorption);
            }
        }
    }

    private static final class VoidMark extends MobEffect {
        private VoidMark() {
            super(MobEffectCategory.HARMFUL, VOID_COLOR);
        }
    }

    private static final class Annihilation extends MobEffect {
        private Annihilation() {
            super(MobEffectCategory.HARMFUL, 0x56569B);
        }

        @Override
        public boolean isDurationEffectTick(int duration, int amplifier) {
            return true;
        }

        @Override
        public void applyEffectTick(LivingEntity entity, int amplifier) {
            if (entity.level().isClientSide || !entity.isAlive()) {
                return;
            }
            var data = entity.getPersistentData();
            int elapsed = data.getInt(DRAIN_TICKS) + 1;
            if (elapsed >= DRAIN_INTERVAL) {
                data.remove(DRAIN_TICKS);
                if (!(entity instanceof Player player) || !player.getAbilities().invulnerable) {
                    entity.setHealth(entity.getHealth() * 0.80F);
                }
            } else {
                data.putInt(DRAIN_TICKS, elapsed);
            }
        }
    }
}
