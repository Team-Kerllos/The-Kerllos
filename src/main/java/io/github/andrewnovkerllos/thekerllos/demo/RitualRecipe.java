// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 有序核心按界面行序写满九格，空气表示空位。无序列表只写非空位，每格取一件。 */
public record RitualRecipe(boolean source, boolean shaped, List<Item> core, List<Item> outer,
                    int cost, Item result, Map<Slot, Item> remainders) {
    public enum Area { CORE, OUTER, CORNER }
    public record Slot(Area area, int index) {}

    // 首次交互时物品注册已完成。
    public static final List<RitualRecipe> ALL = List.of(new RitualRecipe(true, true, List.of(
            Items.AIR, Items.BLUE_ICE, Items.AIR,
            Items.BLUE_ICE, Items.DIAMOND_SWORD, Items.BLUE_ICE,
            Items.AIR, Items.BLUE_ICE, Items.AIR),
            Collections.nCopies(12, TheKerllos.ICE_SHARD.get()), 100,
            TheKerllos.KERLLOS_BLADE.get(), Map.of()));

    /** 基础产物也用于 JEI。供魔量只计一次，启动法杖的费用单独消耗。 */
    public ItemStack baseResult() {
        var stack = new ItemStack(result);
        if (cost > 0) {
            ManaStorage.set(ManaStorage.itemTag(stack), source ? ManaAttribute.MANA1 : ManaAttribute.MANA2, cost);
        }
        return stack;
    }

    /** 每个非空槽仅消耗一件。逐属性累加，禁止截断或溢出造成魔力损失。 */
    ItemStack assemble(List<ItemStack> materials) {
        var stack = baseResult();
        var output = ManaStorage.itemTag(stack);
        for (var material : materials) {
            if (material.isEmpty()) continue;
            var tag = material.getTagElement(ManaStorage.TAG_KEY);
            if (tag == null) continue;
            for (var type : ManaAttribute.values()) {
                int extra = ManaStorage.get(tag, type);
                if (extra <= 0) continue;
                long sum = (long) ManaStorage.get(output, type) + extra;
                if (sum > Integer.MAX_VALUE) return ItemStack.EMPTY;
                ManaStorage.set(output, type, (int) sum);
            }
        }
        if (ManaStorage.itemCapped() && ManaStorage.total(output) > ManaStorage.itemMax()) return ItemStack.EMPTY;
        return stack;
    }

    boolean matches(List<ItemStack> grid, List<ItemStack> ring) {
        if (shaped) {
            if (core.size() != grid.size()) return false;
            for (int i = 0; i < grid.size(); i++) {
                if (grid.get(i).getItem() != core.get(i)) return false;
            }
        } else if (!unordered(core, grid)) {
            return false;
        }
        return unordered(outer, ring);
    }

    private static boolean unordered(List<Item> required, List<ItemStack> slots) {
        List<Item> missing = new ArrayList<>(required);
        for (ItemStack stack : slots) {
            if (!stack.isEmpty() && !missing.remove(stack.getItem())) return false;
        }
        return missing.isEmpty();
    }
}
