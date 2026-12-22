// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana.equipment;

import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * 物品自带魔力（{@code thekerllos:mana}）作为只读自变量的映射层。
 *
 * <p>所有读取均通过 {@link ManaStorage#peekItemTag(ItemStack)} 进行，在魔力消耗与技能施展期间
 * 严格视为常量，绝不扣减或改写物品自身魔力。</p>
 */
public final class EquipmentManaScaling {
    private static volatile SkillParameterModifier skillModifier = SkillParameterModifier.IDENTITY;

    private EquipmentManaScaling() {
    }

    /** 预留给重铸台功能完成后接入的技能参数自变量接口。 */
    @FunctionalInterface
    public interface SkillParameterModifier {
        /** 默认恒等倍率：本版不改动各武器现有伤害、范围与持续时间。 */
        SkillParameterModifier IDENTITY = (stack, attribute, itemMana) -> 1.0d;

        double computeMultiplier(ItemStack stack, ManaAttribute attribute, int itemMana);
    }

    /** 只读读取物品当前携带的指定属性魔力值；无标签或为空时返回 0。 */
    public static int readItemMana(final ItemStack stack, final ManaAttribute attribute) {
        final CompoundTag tag = ManaStorage.peekItemTag(stack);
        return Math.max(0, ManaStorage.get(tag, attribute));
    }

    /**
     * 计算物品同系魔力对技能蓝耗的缩放系数（越小越省蓝）。
     * 采用平滑饱和曲线：{@code 1 - maxDiscount * itemMana / (itemMana + halfSaturation)}。
     */
    public static double costMultiplier(final ItemStack stack, final ManaAttribute attribute) {
        return costMultiplier(stack, attribute, TheKerllosConfig.ITEM_MANA_COST_MAX_DISCOUNT.get(),
                TheKerllosConfig.ITEM_MANA_COST_HALF_SATURATION.get());
    }

    static double costMultiplier(ItemStack stack, ManaAttribute attribute, double maximum, int half) {
        int itemMana = readItemMana(stack, attribute);
        double maxDiscount = Math.max(0.0d, Math.min(0.9d, maximum));
        int halfSaturation = Math.max(1, half);
        final double discount = maxDiscount * (itemMana / (double) ((long) itemMana + halfSaturation));
        return Math.max(0.0d, 1.0d - discount);
    }

    /**
     * 技能效果自变量入口：当前默认返回 1.0，待重铸台功能完成后接入具体技能参数缩放。
     */
    public static double skillMultiplier(final ItemStack stack, final ManaAttribute attribute) {
        final int itemMana = readItemMana(stack, attribute);
        return skillModifier.computeMultiplier(stack, attribute, itemMana);
    }

    /** 替换全局技能参数自变量计算器（供未来重铸台系统与测试使用）。 */
    public static void setSkillModifier(final SkillParameterModifier modifier) {
        skillModifier = modifier == null ? SkillParameterModifier.IDENTITY : modifier;
    }
}
