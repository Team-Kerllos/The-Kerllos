// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.etching;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaScaling;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 武器上全部已蚀刻刻印的只读聚合结果，并接入 {@link EquipmentManaScaling} 作为刻印生效时的自变量钩子。
 */
public record EtchingProfile(
        double attackDamageDelta,
        double attackSpeedDelta,
        double manaCostDelta,
        double durabilitySaveChance,
        double damageTakenDelta,
        double executeBonus,
        double firstStrikeBonus,
        double lastStandBonus,
        double highHpPenalty,
        double killManaRestore) {

    public static final EtchingProfile EMPTY =
            new EtchingProfile(0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public boolean isEmpty() {
        return this == EMPTY;
    }

    /** 主动技能魔力消耗倍率（同类完整加算）。 */
    public double manaCostMultiplier() {
        return 1.0D + manaCostDelta;
    }

    /** 手持武器时自身承受伤害倍率。 */
    public double damageTakenMultiplier() {
        return 1.0D + damageTakenDelta;
    }

    /** 只读解析物品全部已蚀刻刻印，绝不修改物品 NBT。 */
    public static EtchingProfile of(final ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag()) {
            return EMPTY;
        }
        final List<String> ids = EtchingData.peekAppliedIds(stack);
        if (ids.isEmpty()) {
            return EMPTY;
        }
        var legacy = legacy(stack, ids);
        CastStats v = CastStats.of(stack);
        return new EtchingProfile(legacy.attackDamageDelta + v.pct("melee") + v.pct("direct"),
                legacy.attackSpeedDelta + v.pct("attack"), legacy.manaCostDelta + v.pct("mana"),
                legacy.durabilitySaveChance + v.pct("save"), legacy.damageTakenDelta + v.pct("taken"),
                legacy.executeBonus, legacy.firstStrikeBonus, legacy.lastStandBonus,
                legacy.highHpPenalty, legacy.killManaRestore);
    }

    static EtchingProfile legacy(ItemStack stack, List<String> ids) {
        final ManaAttribute primary = EquipmentManaRegistry.costOf(stack)
                .map(c -> c.attribute())
                .orElse(ManaAttribute.MANA1);
        final double manaScale = EquipmentManaScaling.skillMultiplier(stack, primary);

        double atk = 0, spd = 0, mana = 0, dur = 0, taken = 0;
        double exec = 0, first = 0, stand = 0, highPen = 0, killMana = 0;
        boolean any = false;
        for (final String id : ids) {
            final EtchingInscription ins = EtchingRegistry.get(id);
            if (ins == null) {
                continue;
            }
            any = true;
            atk += scalePositive(ins.attackDamagePct(), manaScale);
            spd += scalePositive(ins.attackSpeedPct(), manaScale);
            mana += ins.manaCostPct() < 0 ? ins.manaCostPct() * manaScale : ins.manaCostPct();
            dur += scalePositive(ins.durabilitySaveChance(), manaScale);
            taken += ins.damageTakenPct();
            exec += scalePositive(ins.executeBonusPct(), manaScale);
            first += scalePositive(ins.firstStrikeBonusPct(), manaScale);
            stand += scalePositive(ins.lastStandBonusPct(), manaScale);
            highPen += ins.highHpPenaltyPct();
            killMana += scalePositive(ins.killManaRestorePct(), manaScale);
        }
        if (!any) {
            return EMPTY;
        }
        return new EtchingProfile(atk, spd, mana, dur, taken, exec, first, stand, highPen, killMana);
    }

    private static double scalePositive(final double value, final double scale) {
        return value > 0.0D ? value * scale : value;
    }
}
