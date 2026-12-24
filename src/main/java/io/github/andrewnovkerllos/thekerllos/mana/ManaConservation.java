// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.item.CreativeGravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;

/**
 * 物品合成魔力守恒结算：
 * 汇总配方注入魔力与每件实际消耗原料的四项魔力（显式 NBT 优先，否则取固有本源），
 * 按产物件数精确整除分摊；出现不可整除、整数溢出或超过物品总上限时返回空栈拦截。
 * 当单件产物魔力恰好等于其固有本源且其余三项为 0 时，不写入冗余 NBT 以保持正常堆叠。
 */
public final class ManaConservation {
    private ManaConservation() {
    }

    /** 读取单件物品的四项实际魔力并累加到 {@code totals}（长度 4，按 {@link ManaAttribute} 顺序）。 */
    public static void addItemMana(final long[] totals, final ItemStack stack) {
        // 引力法杖独立计费，余额及附带属性均不向下游产物转移。
        if (stack.isEmpty() || stack.getItem() instanceof GravityStaffItem
                || stack.getItem() instanceof CreativeGravityStaffItem) {
            return;
        }
        final CompoundTag tag = stack.getTagElement(ManaStorage.TAG_KEY);
        if (tag != null && !tag.isEmpty()) {
            for (final ManaAttribute attr : ManaAttribute.values()) {
                final int value = ManaStorage.get(tag, attr);
                if (value > 0) {
                    totals[attr.ordinal()] += value;
                }
            }
            return;
        }
        final int inherent = SourceCarrier.inherentSource(stack.getItem());
        if (inherent > 0) {
            totals[ManaAttribute.MANA1.ordinal()] += inherent;
        }
    }

    /** 物品是否带有任意正数显式魔力 NBT。 */
    public static boolean hasExplicitMana(final ItemStack stack) {
        return !stack.isEmpty() && ManaStorage.total(ManaStorage.peekItemTag(stack)) > 0L;
    }

    /** 物品是否严格满足“仅含指定数量本源且其余三项为 0”（基于显式 NBT）。 */
    public static boolean hasExactSourceOnly(final ItemStack stack, final int expectedSource) {
        if (stack.isEmpty()) {
            return false;
        }
        final CompoundTag tag = ManaStorage.peekItemTag(stack);
        return ManaStorage.get(tag, ManaAttribute.MANA1) == expectedSource
                && ManaStorage.get(tag, ManaAttribute.MANA2) <= 0
                && ManaStorage.get(tag, ManaAttribute.MANA3) <= 0
                && ManaStorage.get(tag, ManaAttribute.MANA4) <= 0;
    }

    /**
     * 按整除规则把总魔力 {@code totals} 分配给 {@code template}（复制后修改）。
     *
     * @return 符合守恒与上限的产物副本；不整除、溢出或超上限时返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack applyExact(final ItemStack template, final long[] totals) {
        if (template.isEmpty() || template.getCount() <= 0) {
            return ItemStack.EMPTY;
        }
        final int count = template.getCount();
        final ManaAttribute[] attributes = ManaAttribute.values();
        final int[] perItem = new int[attributes.length];
        long sumPerItem = 0L;
        for (int i = 0; i < attributes.length; i++) {
            final long total = totals[i];
            if (total < 0L || total % count != 0L) {
                return ItemStack.EMPTY;
            }
            final long each = total / count;
            if (each > Integer.MAX_VALUE) {
                return ItemStack.EMPTY;
            }
            perItem[i] = (int) each;
            sumPerItem += each;
        }
        if (ManaStorage.itemCapped() && sumPerItem > ManaStorage.itemMax()) {
            return ItemStack.EMPTY;
        }
        final ItemStack out = template.copy();
        final int inherent = SourceCarrier.inherentSource(out.getItem());
        final boolean matchesInherent = perItem[ManaAttribute.MANA1.ordinal()] == inherent
                && perItem[ManaAttribute.MANA2.ordinal()] == 0
                && perItem[ManaAttribute.MANA3.ordinal()] == 0
                && perItem[ManaAttribute.MANA4.ordinal()] == 0;
        if (matchesInherent) {
            clearManaTag(out);
            return out;
        }
        final CompoundTag tag = ManaStorage.itemTag(out);
        for (final ManaAttribute attr : attributes) {
            final int value = perItem[attr.ordinal()];
            if (value > 0) {
                ManaStorage.set(tag, attr, value);
            } else {
                tag.remove(attr.id());
            }
        }
        // 固有本源大于 0 但所有属性均被归零时，显式写入 mana1=0 以防止回落固有值凭空刷魔。
        if (sumPerItem == 0L && inherent > 0) {
            ManaStorage.set(tag, ManaAttribute.MANA1, 0);
        }
        return out;
    }

    /** 汇总配方基础注入魔力与多件被消耗原料，返回守恒产物或空栈。 */
    public static ItemStack assemble(final ItemStack template, final int baseSource, final int baseVoid,
                                     final Iterable<ItemStack> consumedMaterials) {
        final long[] totals = new long[ManaAttribute.values().length];
        if (baseSource > 0) {
            totals[ManaAttribute.MANA1.ordinal()] += baseSource;
        }
        if (baseVoid > 0) {
            totals[ManaAttribute.MANA2.ordinal()] += baseVoid;
        }
        for (final ItemStack material : consumedMaterials) {
            addItemMana(totals, material);
        }
        return applyExact(template, totals);
    }

    /** 汇总容器内所有非空槽位（每格计消耗 1 件）的魔力并套用到产物。 */
    public static ItemStack assembleFromContainer(final ItemStack template, final int baseSource,
                                                  final Container container) {
        final long[] totals = new long[ManaAttribute.values().length];
        if (baseSource > 0) {
            totals[ManaAttribute.MANA1.ordinal()] += baseSource;
        }
        for (int i = 0; i < container.getContainerSize(); i++) {
            addItemMana(totals, container.getItem(i));
        }
        return applyExact(template, totals);
    }

    /**
     * 熔炉/高炉（3 槽及以上容器，槽 2 为输出槽）防异值混堆守卫：
     * 若输出槽已有物品，则必须与新产物物品种类及全部 NBT（含四项魔力）完全一致且不超出堆叠上限，
     * 防止原版 {@code AbstractFurnaceBlockEntity#burn} 仅按物品相同执行 {@code grow} 导致魔力复制或丢失。
     * 单槽配方查询容器直接放行以保持配方书/JEI/单测兼容。
     */
    public static boolean fitsFurnaceOutput(final Container container, final ItemStack assembled) {
        if (assembled.isEmpty()) {
            return false;
        }
        if (container.getContainerSize() < 3) {
            return true;
        }
        final ItemStack existing = container.getItem(2);
        if (existing.isEmpty()) {
            return true;
        }
        if (!ItemStack.isSameItemSameTags(existing, assembled)) {
            return false;
        }
        final int limit = Math.min(container.getMaxStackSize(), existing.getMaxStackSize());
        return existing.getCount() + assembled.getCount() <= limit;
    }

    /**
     * 供工作台配方 {@code getResultItem}（JEI / 配方书展示）使用：
     * 仅当所有非空原料槽的候选物品具有确定固有本源时，推导出普通原料下的成品展示栈。
     */
    public static ItemStack displayCraftingResult(final ItemStack baseResult, final List<Ingredient> ingredients) {
        if (baseResult.isEmpty()) {
            return baseResult;
        }
        final long[] totals = new long[ManaAttribute.values().length];
        for (final Ingredient ingredient : ingredients) {
            if (ingredient.isEmpty()) {
                continue;
            }
            final ItemStack[] candidates = ingredient.getItems();
            if (candidates.length == 0) {
                return baseResult;
            }
            int commonInherent = -1;
            for (final ItemStack candidate : candidates) {
                if (candidate.isEmpty() || candidate.getTagElement(ManaStorage.TAG_KEY) != null) {
                    return baseResult;
                }
                final int inherent = SourceCarrier.inherentSource(candidate.getItem());
                if (commonInherent < 0) {
                    commonInherent = inherent;
                } else if (commonInherent != inherent) {
                    return baseResult;
                }
            }
            if (commonInherent > 0) {
                totals[ManaAttribute.MANA1.ordinal()] += commonInherent;
            }
        }
        if (totals[ManaAttribute.MANA1.ordinal()] == 0L) {
            return baseResult;
        }
        final ItemStack computed = applyExact(baseResult, totals);
        return computed.isEmpty() ? baseResult : computed;
    }

    /** 移除物品上的 {@code thekerllos:mana} 子标签；若根标签随之变空则清为 null。 */
    public static void clearManaTag(final ItemStack stack) {
        final CompoundTag root = stack.getTag();
        if (root == null || !root.contains(ManaStorage.TAG_KEY)) {
            return;
        }
        root.remove(ManaStorage.TAG_KEY);
        if (root.isEmpty()) {
            stack.setTag(null);
        }
    }
}
