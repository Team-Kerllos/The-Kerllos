// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.effect;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 屑派相关状态效果：「屑脆」易伤与「眩晕」硬控。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class CrumbEffects {
    private static final String STUN_SPEED_MODIFIER_UUID = "9f63547b-58b7-4c32-8941-29a6f1d4e312";

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, TheKerllos.MODID);

    /** 屑脆：拥有该效果的生物受到的伤害 +15%（每级 +10%），增伤类型与原伤害类型一致。 */
    public static final RegistryObject<MobEffect> CRUMB_FRAGILE =
            EFFECTS.register("crumb_fragile", CrumbFragileEffect::new);

    /** 眩晕：无法移动、跳跃、蓄力或发动攻击。 */
    public static final RegistryObject<MobEffect> STUN =
            EFFECTS.register("stun", StunEffect::new);

    public static final RegistryObject<MobEffect> DISSOLUTION =
            EFFECTS.register("dissolution", () -> new MobEffect(MobEffectCategory.HARMFUL, 0x16C6BC) {});
    private static final TagKey<DamageType> PHYSICAL = TagKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(TheKerllos.MODID, "physical"));

    private CrumbEffects() {
    }

    /** 屑脆伤害倍率：I 级 1.15，每提升一级 +0.10（II 级 1.25、III 级 1.35）。 */
    public static float fragileDamageMultiplier(final int amplifier) {
        return 1.15F + 0.10F * Math.max(0, amplifier);
    }

    /**
     * 在 LivingHurtEvent 阶段直接放大伤害数值，确保增加的伤害沿用同一 DamageSource，
     * 伤害类型、攻击者、护甲与抗性规则与原伤害完全一致且不引发递归或无敌帧吞伤。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(final LivingHurtEvent event) {
        final LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0.0F) {
            return;
        }
        var dissolution = target.getEffect(DISSOLUTION.get());
        if (dissolution != null && event.getSource().is(PHYSICAL)) {
            event.setAmount(event.getAmount() * (1F + 0.1F * (dissolution.getAmplifier() + 1)));
        }
        final MobEffectInstance fragile = target.getEffect(CRUMB_FRAGILE.get());
        if (fragile == null) {
            return;
        }
        event.setAmount(event.getAmount() * fragileDamageMultiplier(fragile.getAmplifier()));
    }

    /** 眩晕期间禁止生物主动发起攻击。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingAttack(final LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        final var attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity living && living.hasEffect(STUN.get())) {
            event.setCanceled(true);
        }
    }

    /** 眩晕期间禁止怪物锁定新目标。 */
    @SubscribeEvent
    public static void onChangeTarget(final LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (event.getEntity().hasEffect(STUN.get()) && event.getNewTarget() != null) {
            event.setCanceled(true);
        }
    }

    /** 眩晕期间压制主动起跳速度。 */
    @SubscribeEvent
    public static void onLivingJump(final LivingEvent.LivingJumpEvent event) {
        final LivingEntity entity = event.getEntity();
        if (entity.hasEffect(STUN.get())) {
            final Vec3 motion = entity.getDeltaMovement();
            if (motion.y > 0.0D) {
                entity.setDeltaMovement(motion.x, 0.0D, motion.z);
            }
        }
    }

    private static final class CrumbFragileEffect extends MobEffect {
        private CrumbFragileEffect() {
            super(MobEffectCategory.HARMFUL, 0xD6B485);
        }
    }

    private static final class StunEffect extends MobEffect {
        private StunEffect() {
            super(MobEffectCategory.HARMFUL, 0xE8C14F);
            addAttributeModifier(Attributes.MOVEMENT_SPEED, STUN_SPEED_MODIFIER_UUID, -1.0D,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
        }

        @Override
        public boolean isDurationEffectTick(final int duration, final int amplifier) {
            return true;
        }

        @Override
        public void applyEffectTick(final LivingEntity entity, final int amplifier) {
            if (entity.isUsingItem()) {
                entity.stopUsingItem();
            }
            if (entity instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setTarget(null);
                mob.setAggressive(false);
                mob.xxa = 0.0F;
                mob.zza = 0.0F;
            }
        }
    }
}
