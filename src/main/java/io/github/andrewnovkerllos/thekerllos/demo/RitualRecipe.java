// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 有序核心按界面行序写满九格，空气表示空位。无序列表只写非空位，每格取一件。 */
public record RitualRecipe(boolean source, boolean shaped, List<Item> core, List<Item> outer,
                    int cost, boolean crystalsOnly, Item result, Map<Slot, Item> remainders) {
    public enum Area { CORE, OUTER, CORNER }
    public record Slot(Area area, int index) {}

    // 首次交互时物品注册已完成。
    public static final List<RitualRecipe> ALL = List.of(new RitualRecipe(true, true, List.of(
            Items.AIR, Items.BLUE_ICE, Items.AIR,
            Items.BLUE_ICE, Items.DIAMOND_SWORD, Items.BLUE_ICE,
            Items.AIR, Items.BLUE_ICE, Items.AIR),
            Collections.nCopies(12, TheKerllos.ICE_SHARD.get()), 100, true,
            TheKerllos.KERLLOS_BLADE.get(), Map.of()));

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
