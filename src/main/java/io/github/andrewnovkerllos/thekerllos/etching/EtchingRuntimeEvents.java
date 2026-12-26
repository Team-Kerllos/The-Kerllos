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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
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
    private static final UUID SPEED = UUID.fromString("bb185940-cf05-45bf-a151-782ecc01cc8c");
    private static final UUID RESIST = UUID.fromString("bb185940-cf05-45bf-a151-782ecc01cc8d");

    @SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END || !(event.player instanceof ServerPlayer player))return;
        CastStats.repair(player);
        var stats=player.isAlive()&&!player.isSpectator()?CastStats.of(CastStats.held(player)):CastStats.EMPTY;
        modify(player,SPEED,Attributes.MOVEMENT_SPEED,stats.pct("speed"),AttributeModifier.Operation.MULTIPLY_TOTAL);
        modify(player,RESIST,Attributes.KNOCKBACK_RESISTANCE,stats.pct("resist"),AttributeModifier.Operation.ADDITION);
    }

    private static void modify(ServerPlayer player,UUID id,net.minecraft.world.entity.ai.attributes.Attribute attr,
                               double value,AttributeModifier.Operation operation){
        var instance=player.getAttribute(attr);
        if(instance==null)return;
        var old=instance.getModifier(id);
        if(old!=null&&old.getAmount()==value)return;
        if(old!=null)instance.removeModifier(id);
        if(value!=0)instance.addTransientModifier(new AttributeModifier(id,"蚀刻持有",value,operation));
    }

    @SubscribeEvent
    public static void knockback(net.minecraftforge.event.entity.living.LivingKnockBackEvent event){
        double extra=CastStats.of(CastStats.held(event.getEntity())).pct("knock");
        if(extra!=0)event.setStrength((float)(event.getStrength()*(1+extra)));
    }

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

    /**
     * 仅在物品真实发生耐久损耗时按蚀刻耐久概率减免（不回修已有损伤）或追加损耗。
     */
    public static int adjustDurabilityDamage(final ItemStack stack, final int amount, final RandomSource random) {
        if (amount <= 0 || stack.isEmpty() || !stack.isDamageableItem()) {
            return amount;
        }
        final EtchingProfile profile = EtchingProfile.of(stack);
        if (profile.isEmpty()) {
            return amount;
        }
        final double chance = profile.durabilitySaveChance();
        if (Math.abs(chance) <= 1e-6) {
            return amount;
        }
        int adjusted = amount;
        if (chance > 0.0D) {
            for (int i = 0; i < amount; i++) {
                if (random.nextDouble() < chance) {
                    adjusted--;
                }
            }
        } else {
            // 合计超过 100% 的额外磨损，先结算整数部分，余数按每点原始损耗独立掷一次。
            int whole = (int) Math.floor(-chance);
            double remainder = -chance - whole;
            long total = (long) amount * (whole + 1L);
            for (int i = 0; i < amount && remainder > 0; i++) {
                if (random.nextDouble() < remainder) total++;
            }
            return (int) Math.min(Integer.MAX_VALUE, total);
        }
        return Math.max(0, adjusted);
    }

    /** 过滤非武器环境/反伤/虚空类伤害，避免无关伤害触发主手蚀刻词条。 */
    private static boolean isApplicableAttackSource(final DamageSource source) {
        return !source.is(DamageTypes.THORNS)
                && !source.is(DamageTypes.ON_FIRE)
                && !source.is(DamageTypes.IN_FIRE)
                && !source.is(DamageTypes.LAVA)
                && !source.is(DamageTypes.FALL)
                && !source.is(DamageTypes.DROWN)
                && !source.is(DamageTypes.STARVE)
                && !source.is(DamageTypes.IN_WALL)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @SubscribeEvent
    public static void onLivingHurt(final LivingHurtEvent event) {
        final LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getAmount() <= 0.0F) {
            return;
        }
        float amount = event.getAmount();

        var direct=event.getSource().getDirectEntity();
        if (direct instanceof net.minecraft.world.entity.projectile.AbstractArrow
                && !(direct instanceof io.github.andrewnovkerllos.thekerllos.entity.FateArrow)) {
            amount=CastStats.from(direct).projectile(victim,amount,false);
        }
        // 1. 攻击者主手持蚀刻武器：条件增减伤（耐久修正已迁至 ItemStack.hurt 真实扣耐久处）。
        if (isApplicableAttackSource(event.getSource())
                && event.getSource().getEntity() instanceof LivingEntity attacker
                && attacker != victim) {
            final ItemStack weapon = attacker.getMainHandItem();
            final EtchingProfile atkProfile = direct == attacker ? EtchingProfile.of(weapon)
                    : CastStats.from(direct).legacyProfile();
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
                if (direct == attacker && (event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getSource().is(DamageTypes.MOB_ATTACK))) {
                    var stats=CastStats.of(weapon);
                    if(victim.getHealth()>=targetMax-0.01F)mul+=stats.pct("first");
                    if(targetRatio<0.25F)mul+=stats.pct("execute");
                    if(targetRatio>0.75F)mul+=stats.pct("high");
                }
                amount *= (float)mul;
            }
        }

        // 2. 受击者主手持蚀刻武器：破绽/狂热承受伤害增幅（排除虚空/无视无敌伤害）。
        if (!event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && event.getSource().getEntity() != victim) {
            final EtchingProfile defProfile = EtchingProfile.of(CastStats.held(victim));
            amount *= (float)(defProfile.damageTakenMultiplier()+CastStats.vulnerable(victim));
        }

        event.setAmount(Math.max(0F, amount));
    }

    @SubscribeEvent
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide || !isApplicableAttackSource(event.getSource())) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || killer == event.getEntity()) {
            return;
        }
        var direct = event.getSource().getDirectEntity();
        var stats = CastStats.from(direct);
        final ItemStack weapon = killer.getMainHandItem();
        final EtchingProfile profile = direct == killer ? EtchingProfile.of(weapon) : stats.legacyProfile();
        if (profile.killManaRestore() <= 0.0D) {
            return;
        }
        final long now = killer.level().getGameTime();
        final Long readyAt = KILL_RESTORE_READY_AT.get(killer.getUUID());
        if (readyAt != null && now < readyAt) {
            return;
        }
        final ManaAttribute attr = direct != killer ? ManaAttribute.values()[stats.get("school")]
                : EquipmentManaRegistry.costOf(weapon)
                .map(c -> c.attribute())
                .orElse(ManaAttribute.MANA1);
        final int effectiveMax = EquipmentManaBonusService.effectiveCapacityOf(killer, attr);
        if (effectiveMax <= 0) {
            return;
        }
        final CompoundTag peek = ManaStorage.peekPlayerTag(killer);
        final int current = Math.max(0, ManaStorage.get(peek, attr));
        final long otherTotal = ManaStorage.totalExcept(peek, attr);
        final int maxByGlobal = (int) Math.max(0L, (long) ManaStorage.playerMax() - otherTotal);
        final int targetCap = Math.min(effectiveMax, maxByGlobal);
        final int gain = Math.max(1, (int) Math.floor(effectiveMax * profile.killManaRestore()));
        final int next = Math.min(targetCap, current + gain);
        if (next > current) {
            ManaStorage.set(ManaStorage.playerTag(killer), attr, next);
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
