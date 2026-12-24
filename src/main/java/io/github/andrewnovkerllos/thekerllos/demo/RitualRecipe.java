// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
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
    public static final RitualRecipe TIDAL_OATH = new RitualRecipe(true, true, List.of(
            Items.AIR, TheKerllos.TIDAL_CRYSTAL.get(), Items.AIR,
            TheKerllos.ABYSSAL_PEARL.get(), Items.TRIDENT, TheKerllos.ABYSSAL_PEARL.get(),
            Items.AIR, TheKerllos.TIDAL_CRYSTAL.get(), Items.AIR),
            List.of(Items.PRISMARINE_CRYSTALS, Items.NAUTILUS_SHELL, Items.SEA_LANTERN,
                    Items.PRISMARINE_CRYSTALS, Items.PRISMARINE_CRYSTALS,
                    Items.NAUTILUS_SHELL, Items.NAUTILUS_SHELL, Items.SPONGE, Items.SPONGE,
                    Items.SEA_LANTERN, Items.NAUTILUS_SHELL, Items.PRISMARINE_CRYSTALS),
            500, TheKerllos.TIDAL_OATH.get(), Map.of());
    public static final RitualRecipe ICE_BLADE = new RitualRecipe(true, true, List.of(
            TheKerllos.FROST_STEEL_INGOT.get(), Items.BLUE_ICE, TheKerllos.FROST_STEEL_INGOT.get(),
            Items.BLUE_ICE, Items.DIAMOND_SWORD, Items.BLUE_ICE,
            TheKerllos.FROST_STEEL_INGOT.get(), Items.BLUE_ICE, TheKerllos.FROST_STEEL_INGOT.get()),
            Collections.nCopies(12, TheKerllos.ICE_SHARD.get()), 100,
            TheKerllos.KERLLOS_BLADE.get(), Map.of());
    // 外围列表顺序仅用于 JEI 展示。
    public static final RitualRecipe DAY_NIGHT_CYCLE = new RitualRecipe(true, true, List.of(
            TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.CONFLUENCE_INGOT.get(),
            TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.CONFLUENCE_INGOT.get(), TheKerllos.SOURCE_CRYSTAL.get(),
            Items.DIAMOND_SWORD, TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.SOURCE_CRYSTAL.get()),
            List.of(
                    Items.CLOCK, Items.DAYLIGHT_DETECTOR, Items.CLOCK,
                    Items.CLOCK, Items.CLOCK,
                    Items.DAYLIGHT_DETECTOR, Items.DAYLIGHT_DETECTOR,
                    Items.CLOCK, Items.CLOCK,
                    Items.CLOCK, Items.DAYLIGHT_DETECTOR, Items.CLOCK),
            2000, TheKerllos.DAY_NIGHT_CYCLE.get(), Map.of());
    public static final RitualRecipe VOID_BLADE = new RitualRecipe(false, true, List.of(
            TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get(), Items.ENDER_EYE, TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get(),
            Items.ECHO_SHARD, Items.DIAMOND_SWORD, Items.ECHO_SHARD,
            TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get(), TheKerllos.VOID_REACTION_CORE.get(),
            TheKerllos.VOID_OBSIDIAN_BRICKS_ITEM.get()),
            List.of(
                    TheKerllos.VOID_SAND_ITEM.get(), Items.ENDER_PEARL, Items.ENDER_PEARL,
                    TheKerllos.VOID_SAND_ITEM.get(), TheKerllos.VOID_SAND_ITEM.get(),
                    Items.ENDER_PEARL, Items.ENDER_PEARL, TheKerllos.VOID_SAND_ITEM.get()),
            750, TheKerllos.VOID_BLADE.get(), Map.of());
    public static final List<RitualRecipe> ALL = List.of(ICE_BLADE, DAY_NIGHT_CYCLE, TIDAL_OATH, VOID_BLADE);

    public static ItemStack displayIngredient(Item item) {
        if (item == TheKerllos.CONFLUENCE_INGOT.get()) {
            return SourceGildedIngotItem.infused(item);
        }
        return item == TheKerllos.TIDAL_CRYSTAL.get()
                ? SourceEnrichmentBasinBlockEntity.createTidalCrystal() : new ItemStack(item);
    }

    /** JEI 和创造栏使用标准材料，实际仪式按投入物的真实余额结算。 */
    public ItemStack baseResult() {
        var materials = java.util.stream.Stream.concat(core.stream(), outer.stream())
                .filter(item -> item != Items.AIR).map(RitualRecipe::displayIngredient).toList();
        // 服务器自定义物品上限可能禁止标准配方，避免将空栈交给创造栏。
        var preview = materials.stream().anyMatch(ItemStack::isEmpty) ? ItemStack.EMPTY : assemble(materials);
        return preview.isEmpty() ? new ItemStack(result) : preview;
    }

    /** 每个非空槽仅消耗一件。逐属性累加（含固有本源与显式魔力），禁止截断或溢出造成魔力损失。 */
    ItemStack assemble(List<ItemStack> materials) {
        return ManaConservation.assemble(new ItemStack(result),
                source ? cost : 0,
                source ? 0 : cost,
                materials);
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
