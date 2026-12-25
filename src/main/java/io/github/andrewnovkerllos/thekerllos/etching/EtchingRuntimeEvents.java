// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 蚀刻通用刻印池的运行时效果挂钩（属性修饰、条件伤害、耐久概率、击杀回蓝）。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class EtchingRuntimeEvents {
    private static final UUID ATK_DAMAGE_UUID = UUID.fromString("92f040b4-29d7-4f88-a7de-4b92e955f101");
    private static final UUID ATK_SPEED_UUID = UUID.fromString("92f040b4-29d7-4f88-a7de-4b92e955f102");
    private static final long KILL_RESTORE_COOLDOWN_TICKS = 60L;

    private static final Map<UUID, Long> KILL_RESTORE_READY_AT = new HashMap<>();

    private EtchingRuntimeEvents() {
    }

    @SubscribeEvent
    public static void onItemAttributes(final ItemAttributeModifierEvent event) {
        if (event.getSlotType() != EquipmentSlot.MAINHAND) {
            return;
        }
        final EtchingProfile profile = EtchingProfile.of(event.getItemStack());
        if (profile.isEmpty()) {
            return;
        }
        if (Math.abs(profile.attackDamageDelta()) > 1e-6) {
            event.addModifier(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                    ATK_DAMAGE_UUID, "thekerllos:etching_damage",
                    profile.attackDamageDelta(), AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        if (Math.abs(profile.attackSpeedDelta()) > 1e-6) {
            event.addModifier(Attributes.ATTACK_SPEED, new AttributeModifier(
                    ATK_SPEED_UUID, "thekerllos:etching_speed",
                    profile.attackSpeedDelta(), AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(final LivingHurtEvent event) {
        final LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getAmount() <= 0.0F) {
            return;
        }
        float amount = event.getAmount();

        // 1. 攻击者主手持蚀刻武器：条件增减伤 + 耐久概率修饰。
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim) {
            final ItemStack weapon = attacker.getMainHandItem();
            final EtchingProfile atkProfile = EtchingProfile.of(weapon);
            if (!atkProfile.isEmpty()) {
                double mul = 1.0D;
                final float targetMax = Math.max(1.0F, victim.getMaxHealth());
                final float targetRatio = victim.getHealth() / targetMax;
                if (atkProfile.firstStrikeBonus() > 0.0D && victim.getHealth() >= targetMax - 0.01F) {
                    mul += atkProfile.firstStrikeBonus();
                }
                if (atkProfile.executeBonus() > 0.0D && targetRatio <= 0.25F) {
                    mul += atkProfile.executeBonus();
                }
                if (atkProfile.lastStandBonus() > 0.0D
                        && attacker.getHealth() / Math.max(1.0F, attacker.getMaxHealth()) <= 0.35F) {
                    mul += atkProfile.lastStandBonus();
                }
                if (atkProfile.highHpPenalty() < 0.0D && targetRatio >= 0.75F) {
                    mul += atkProfile.highHpPenalty();
                }
                amount *= (float) Math.max(0.25D, mul);

                // 耐久修正：仅作用于可耐久武器且排除创造模式玩家。
                if (weapon.isDamageableItem() && !(attacker instanceof ServerPlayer sp && sp.getAbilities().instabuild)) {
                    final double durChance = atkProfile.durabilitySaveChance();
                    if (durChance < 0.0D && attacker.getRandom().nextDouble() < -durChance) {
                        weapon.hurtAndBreak(1, attacker, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
                    } else if (durChance > 0.0D && weapon.getDamageValue() > 0
                            && attacker.getRandom().nextDouble() < durChance) {
                        weapon.setDamageValue(Math.max(0, weapon.getDamageValue() - 1));
                    }
                }
            }
        }

        // 2. 受击者主手持蚀刻武器：破绽/狂热承受伤害增幅。
        final EtchingProfile defProfile = EtchingProfile.of(victim.getMainHandItem());
        if (!defProfile.isEmpty() && Math.abs(defProfile.damageTakenDelta()) > 1e-6) {
            amount *= (float) defProfile.damageTakenMultiplier();
        }

        event.setAmount(amount);
    }

    @SubscribeEvent
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || killer == event.getEntity()) {
            return;
        }
        final ItemStack weapon = killer.getMainHandItem();
        final EtchingProfile profile = EtchingProfile.of(weapon);
        if (profile.killManaRestore() <= 0.0D) {
            return;
        }
        final long now = killer.level().getGameTime();
        final Long readyAt = KILL_RESTORE_READY_AT.get(killer.getUUID());
        if (readyAt != null && now < readyAt) {
            return;
        }
        final ManaAttribute attr = EquipmentManaRegistry.costOf(weapon)
                .map(c -> c.attribute())
                .orElse(ManaAttribute.MANA1);
        final int effectiveMax = EquipmentManaBonusService.effectiveCapacityOf(killer, attr);
        if (effectiveMax <= 0) {
            return;
        }
        final int gain = Math.max(1, (int) Math.floor(effectiveMax * profile.killManaRestore()));
        final CompoundTag tag = ManaStorage.playerTag(killer);
        final int current = ManaStorage.get(tag, attr);
        final int next = Math.min(effectiveMax, current + gain);
        if (next > current) {
            ManaStorage.set(tag, attr, next);
            ManaSyncService.sendIfChanged(killer);
            KILL_RESTORE_READY_AT.put(killer.getUUID(), now + KILL_RESTORE_COOLDOWN_TICKS);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(final PlayerEvent.PlayerLoggedOutEvent event) {
        KILL_RESTORE_READY_AT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event) {
        KILL_RESTORE_READY_AT.clear();
    }
}
