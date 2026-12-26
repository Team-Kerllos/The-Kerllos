// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingData;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingTargets;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 萤红结晶砂轮合成与重铸洗净逻辑（纯计算，可供 GUI 与 GameTest 共用）。
 *
 * <p>支持两类操作：</p>
 * <ol>
 *     <li><b>重铸洗净刻印</b>：任意已蚀刻（含刻印或已消耗蚀刻机会）的可蚀刻武器 + 一瓶源质果汁，
 *     清除全部刻印并重置蚀刻机会，完整保留原有附魔、耐久、自定义名称与物品自带魔力。</li>
 *     <li><b>原版砂轮全部功能</b>：合并两件同类可耐久装备（含本模组全部可耐久装备，附 5% 原版耐久奖励）并剔除非诅咒附魔，
 *     或单件物品剔除非诅咒附魔并返还经验。</li>
 * </ol>
 */
public final class RedglowGrindstoneLogic {
    private RedglowGrindstoneLogic() {
    }

    public record Outcome(ItemStack output, int consumeTop, int consumeBottom, int experience, boolean cleansing) {
        public static final Outcome EMPTY = new Outcome(ItemStack.EMPTY, 0, 0, 0, false);

        /** 仅由服务端取出结果时调用，刷新预览或取消操作不会返瓶。 */
        public void consumeInputs(net.minecraft.world.Container inputs, net.minecraft.world.entity.player.Player taker) {
            if (isEmpty() || taker.level().isClientSide) return;
            if (consumeTop > 0) inputs.removeItem(0, consumeTop);
            if (consumeBottom > 0) inputs.removeItem(1, consumeBottom);
            if (cleansing) taker.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE), false);
        }

        public boolean isEmpty() {
            return output.isEmpty();
        }
    }

    public static Outcome compute(final ItemStack top, final ItemStack bottom) {
        if (top.isEmpty() && bottom.isEmpty()) {
            return Outcome.EMPTY;
        }
        // 1. 重铸洗净：可蚀刻武器（有进度） + 瓶装源质果汁（任意顺序）。
        final Outcome cleanse = tryCleanse(top, bottom);
        if (!cleanse.isEmpty()) {
            return cleanse;
        }
        // 2. 双槽合并同类可耐久装备（含本模组装备）+ 剔除非诅咒附魔。
        if (!top.isEmpty() && !bottom.isEmpty()) {
            if (top.getItem() != bottom.getItem()
                    || !top.isDamageableItem()
                    || top.getCount() != 1
                    || bottom.getCount() != 1) {
                return Outcome.EMPTY;
            }
            return mergeDamageable(top, bottom);
        }
        // 3. 单槽剔除非诅咒附魔。
        final boolean fromTop = !top.isEmpty();
        final ItemStack single = fromTop ? top : bottom;
        return disenchantSingle(single, fromTop);
    }

    private static Outcome tryCleanse(final ItemStack top, final ItemStack bottom) {
        if (top.isEmpty() || bottom.isEmpty()) {
            return Outcome.EMPTY;
        }
        final boolean topWeapon = isCleanseTarget(top) && bottom.is(TheKerllos.SOURCE_FRUIT_JUICE.get());
        final boolean bottomWeapon = isCleanseTarget(bottom) && top.is(TheKerllos.SOURCE_FRUIT_JUICE.get());
        if (!topWeapon && !bottomWeapon) {
            return Outcome.EMPTY;
        }
        final ItemStack weapon = topWeapon ? top : bottom;
        final ItemStack cleansed = weapon.copy();
        cleansed.setCount(1);
        EtchingData.clearAllForReforge(cleansed);
        return new Outcome(cleansed, 1, 1, 0, true);
    }

    private static boolean isCleanseTarget(final ItemStack stack) {
        return stack.getCount() == 1
                && EtchingTargets.isEtchable(stack)
                && EtchingData.hasAnyProgress(stack);
    }

    private static Outcome mergeDamageable(final ItemStack top, final ItemStack bottom) {
        // 若两件均已有蚀刻进度则拦截合并，防止静默丢失副件刻印。
        final boolean topEtched = EtchingData.hasAnyProgress(top);
        final boolean bottomEtched = EtchingData.hasAnyProgress(bottom);
        if (topEtched && bottomEtched) {
            return Outcome.EMPTY;
        }
        final Map<Enchantment, Integer> curses = new LinkedHashMap<>();
        int xp = collectCursesAndXp(top, curses);
        xp += collectCursesAndXp(bottom, curses);
        // 两件均满耐久且无非诅咒附魔可剥离时禁止空耗合并（对齐原版砂轮）。
        if (top.getDamageValue() == 0 && bottom.getDamageValue() == 0 && xp == 0) {
            return Outcome.EMPTY;
        }

        final int maxDamage = top.getMaxDamage();
        final int remTop = Math.max(0, maxDamage - top.getDamageValue());
        final int remBottom = Math.max(0, maxDamage - bottom.getDamageValue());
        final int bonus = maxDamage * 5 / 100;
        final int newDamage = Math.max(0, maxDamage - (remTop + remBottom + bonus));

        // 优先以带蚀刻进度的那一件作基底，避免静默抹除单侧刻印。
        final ItemStack base = (!topEtched && bottomEtched) ? bottom.copy() : top.copy();
        base.setDamageValue(newDamage);
        // 严格遵循魔力守恒：若合并后超出物品上限或溢出则拦截合并，绝不静默丢魔。
        final ItemStack finalResult = ManaConservation.assemble(base, 0, 0, java.util.List.of(top, bottom));
        if (finalResult.isEmpty()) {
            return Outcome.EMPTY;
        }
        applyStrippedEnchants(finalResult, curses);
        return new Outcome(finalResult, 1, 1, xp, false);
    }

    private static Outcome disenchantSingle(final ItemStack stack, final boolean fromTop) {
        if (stack.getCount() != 1) {
            return Outcome.EMPTY;
        }
        final Map<Enchantment, Integer> enchants = EnchantmentHelper.getEnchantments(stack);
        final Map<Enchantment, Integer> curses = new LinkedHashMap<>();
        int xp = 0;
        boolean strippedAny = false;
        for (final Map.Entry<Enchantment, Integer> entry : enchants.entrySet()) {
            final Enchantment ench = entry.getKey();
            final int level = entry.getValue();
            if (ench.isCurse()) {
                curses.merge(ench, level, Math::max);
            } else {
                strippedAny = true;
                xp += ench.getMinCost(level);
            }
        }
        if (!strippedAny) {
            return Outcome.EMPTY;
        }
        final ItemStack result;
        if (stack.is(Items.ENCHANTED_BOOK)) {
            // 有诅咒时必须保持为附魔书（StoredEnchantments），无诅咒才退化为普通书，并保留物品自带魔力与自定义名。
            result = new ItemStack(curses.isEmpty() ? Items.BOOK : Items.ENCHANTED_BOOK);
            if (stack.hasCustomHoverName()) {
                result.setHoverName(stack.getHoverName());
            }
            final CompoundTag mana = stack.getTagElement(ManaStorage.TAG_KEY);
            if (mana != null && !mana.isEmpty()) {
                result.getOrCreateTag().put(ManaStorage.TAG_KEY, mana.copy());
            }
        } else {
            result = stack.copy();
        }
        applyStrippedEnchants(result, curses);
        return new Outcome(result, fromTop ? 1 : 0, fromTop ? 0 : 1, xp, false);
    }

    private static int collectCursesAndXp(final ItemStack stack, final Map<Enchantment, Integer> curses) {
        int xp = 0;
        for (final Map.Entry<Enchantment, Integer> entry : EnchantmentHelper.getEnchantments(stack).entrySet()) {
            final Enchantment ench = entry.getKey();
            final int level = entry.getValue();
            if (ench.isCurse()) {
                curses.merge(ench, level, Math::max);
            } else {
                xp += ench.getMinCost(level);
            }
        }
        return xp;
    }

    private static void applyStrippedEnchants(final ItemStack stack, final Map<Enchantment, Integer> curses) {
        stack.removeTagKey("Enchantments");
        stack.removeTagKey("StoredEnchantments");
        if (!curses.isEmpty()) {
            EnchantmentHelper.setEnchantments(curses, stack);
        }
        stack.setRepairCost(curses.isEmpty() ? 0 : 1);
    }

    /** 按原版砂轮经验计算公式将最小附魔等级和转换为实际掉落经验值。 */
    public static int rollExperience(final int baseCost, final net.minecraft.util.RandomSource random) {
        if (baseCost <= 0) {
            return 0;
        }
        final int half = (int) Math.ceil(baseCost / 2.0D);
        return half + random.nextInt(Math.max(1, half));
    }
}
