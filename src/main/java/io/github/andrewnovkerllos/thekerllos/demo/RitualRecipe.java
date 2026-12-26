// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 有序核心按界面行序写满九格，空气表示空位。
 * 当 {@code outerTag} 非空时，外围基座必须全部匹配该标签且数量等于 {@code outer.size()}；
 * 否则无序匹配 {@code outer} 列表中的每件物品。
 */
public record RitualRecipe(boolean source, boolean shaped, List<Item> core, List<Item> outer,
                    @Nullable TagKey<Item> outerTag, int cost, Item result, Map<Slot, Item> remainders) {
    public enum Area { CORE, OUTER, CORNER }
    public record Slot(Area area, int index) {}

    public RitualRecipe(boolean source, boolean shaped, List<Item> core, List<Item> outer,
                        int cost, Item result, Map<Slot, Item> remainders) {
        this(source, shaped, core, outer, null, cost, result, remainders);
    }

    // 首次交互时物品注册已完成。
    public static final RitualRecipe VITALITY_INGOT = new RitualRecipe(true, true, List.of(
            Items.AIR, Items.EMERALD, Items.AIR,
            Items.EMERALD, Items.IRON_INGOT, Items.EMERALD,
            Items.AIR, Items.EMERALD, Items.AIR),
            Collections.nCopies(12, Items.OAK_SAPLING), ItemTags.SAPLINGS,
            SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB,
            TheKerllos.VITALITY_INGOT.get(),
            Map.of(
                    new Slot(Area.CORE, 1), Items.EMERALD,
                    new Slot(Area.CORE, 3), Items.EMERALD,
                    new Slot(Area.CORE, 5), Items.EMERALD,
                    new Slot(Area.CORE, 7), Items.EMERALD));
    public static final RitualRecipe WIND_PERCH_BOW = new RitualRecipe(true, true, List.of(
            TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.MYSTIC_LEAF.get(), TheKerllos.SOURCE_CRYSTAL.get(),
            TheKerllos.VITALITY_INGOT.get(), Items.BOW, TheKerllos.VITALITY_INGOT.get(),
            TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.MYSTIC_LEAF.get(), TheKerllos.SOURCE_CRYSTAL.get()),
            Collections.nCopies(12, Items.FEATHER), 2000,
            TheKerllos.WIND_PERCH_BOW.get(), Map.of());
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
    /** 逆命之弩虚无仪式：原版弩配方铁锭替换为魂焰锭，外围任意放置 4 块虚无黑曜石，消耗 1 罐（1000）虚无魔力。 */
    public static final RitualRecipe FATE_CROSSBOW = new RitualRecipe(false, true, List.of(
            Items.STICK, TheKerllos.SOUL_FLAME_INGOT.get(), Items.STICK,
            Items.STRING, Items.TRIPWIRE_HOOK, Items.STRING,
            Items.AIR, Items.STICK, Items.AIR),
            List.of(
                    TheKerllos.VOID_OBSIDIAN_ITEM.get(), Items.AIR, Items.AIR,
                    TheKerllos.VOID_OBSIDIAN_ITEM.get(), TheKerllos.VOID_OBSIDIAN_ITEM.get(),
                    Items.AIR, Items.AIR, TheKerllos.VOID_OBSIDIAN_ITEM.get()),
            io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity.CAPACITY,
            TheKerllos.FATE_CROSSBOW.get(), Map.of());
    /** 篡位者虚无仪式：中央熔金锭/紫水晶块/镶金黑石/虚无魂晶/烈焰棒，外围 2 反应核心 + 2 虚无沙 + 4 回响碎片，耗 2000 虚无魔力。 */
    public static final RitualRecipe USURPER = new RitualRecipe(false, true, List.of(
            TheKerllos.MOLTEN_GOLD_INGOT.get(), Items.AMETHYST_BLOCK, TheKerllos.MOLTEN_GOLD_INGOT.get(),
            Items.GILDED_BLACKSTONE, TheKerllos.VOID_SOUL_CRYSTAL.get(), Items.GILDED_BLACKSTONE,
            Items.AIR, Items.BLAZE_ROD, Items.AIR),
            List.of(
                    TheKerllos.VOID_REACTION_CORE.get(), Items.ECHO_SHARD, Items.ECHO_SHARD,
                    TheKerllos.VOID_SAND_ITEM.get(), TheKerllos.VOID_SAND_ITEM.get(),
                    Items.ECHO_SHARD, Items.ECHO_SHARD, TheKerllos.VOID_REACTION_CORE.get()),
            2 * io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity.CAPACITY,
            TheKerllos.USURPER.get(), Map.of());
    /** 收割者虚无仪式：中央魂焰锭/虚无反应核心/下界合金锭/下界合金锄，外围 2 凋灵头颅 + 2 虚无沙 + 4 回响碎片，耗 3000 虚无魔力。 */
    public static final RitualRecipe REAPER = new RitualRecipe(false, true, List.of(
            TheKerllos.SOUL_FLAME_INGOT.get(), TheKerllos.SOUL_FLAME_INGOT.get(), TheKerllos.VOID_REACTION_CORE.get(),
            Items.AIR, Items.NETHERITE_INGOT, TheKerllos.SOUL_FLAME_INGOT.get(),
            Items.NETHERITE_HOE, Items.AIR, Items.AIR),
            List.of(
                    Items.WITHER_SKELETON_SKULL, Items.ECHO_SHARD, Items.ECHO_SHARD,
                    TheKerllos.VOID_SAND_ITEM.get(), TheKerllos.VOID_SAND_ITEM.get(),
                    Items.ECHO_SHARD, Items.ECHO_SHARD, Items.WITHER_SKELETON_SKULL),
            3 * io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity.CAPACITY,
            TheKerllos.REAPER.get(), Map.of());
    /** 萤红结晶砂轮本源仪式：中央砂轮、四角熔金锭、外围四周各 1 充能萤红混合粉，耗 2 颗本源结晶（50 本源）。 */
    public static final RitualRecipe REDGLOW_CRYSTAL_GRINDSTONE = new RitualRecipe(true, true, List.of(
            TheKerllos.MOLTEN_GOLD_INGOT.get(), Items.AIR, TheKerllos.MOLTEN_GOLD_INGOT.get(),
            Items.AIR, Items.GRINDSTONE, Items.AIR,
            TheKerllos.MOLTEN_GOLD_INGOT.get(), Items.AIR, TheKerllos.MOLTEN_GOLD_INGOT.get()),
            List.of(
                    Items.AIR, TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(), Items.AIR,
                    Items.AIR, Items.AIR,
                    TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(), TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(),
                    Items.AIR, Items.AIR,
                    Items.AIR, TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(), Items.AIR),
            2 * SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB,
            TheKerllos.REDGLOW_CRYSTAL_GRINDSTONE_ITEM.get(), Map.of());
    /** 无序之星虚无仪式：四角 4 虚无黑曜石、上下左右相邻 2 同辉锭 + 2 魂焰锭、正中无序结晶，外围 4 本源结晶 + 4 充能萤红混合粉，耗 8 满储罐（8000）虚无魔力。 */
    public static final RitualRecipe DISORDER_STAR = new RitualRecipe(false, true, List.of(
            TheKerllos.VOID_OBSIDIAN_ITEM.get(), TheKerllos.CONFLUENCE_INGOT.get(), TheKerllos.VOID_OBSIDIAN_ITEM.get(),
            TheKerllos.CONFLUENCE_INGOT.get(), TheKerllos.DISORDER_CRYSTAL.get(), TheKerllos.SOUL_FLAME_INGOT.get(),
            TheKerllos.VOID_OBSIDIAN_ITEM.get(), TheKerllos.SOUL_FLAME_INGOT.get(), TheKerllos.VOID_OBSIDIAN_ITEM.get()),
            List.of(
                    TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(),
                    TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(), TheKerllos.SOURCE_CRYSTAL.get(),
                    TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(),
                    TheKerllos.POWERED_REDGLOW_MIXED_DUST.get(), TheKerllos.SOURCE_CRYSTAL.get()),
            8 * io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity.CAPACITY,
            TheKerllos.DISORDER_STAR.get(), Map.of());
    public static final List<RitualRecipe> ALL = List.of(
            ICE_BLADE, VITALITY_INGOT, REDGLOW_CRYSTAL_GRINDSTONE, WIND_PERCH_BOW, DAY_NIGHT_CYCLE, TIDAL_OATH,
            VOID_BLADE, FATE_CROSSBOW, USURPER, REAPER, DISORDER_STAR);

    public static ItemStack displayIngredient(Item item) {
        if (item == TheKerllos.CONFLUENCE_INGOT.get()) {
            return SourceGildedIngotItem.infused(item);
        }
        if (item == TheKerllos.VITALITY_INGOT.get()) {
            return VITALITY_INGOT.baseResult();
        }
        if (item == TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()) {
            return SourceEnrichmentBasinBlockEntity.createChargedDust();
        }
        return item == TheKerllos.TIDAL_CRYSTAL.get()
                ? SourceEnrichmentBasinBlockEntity.createTidalCrystal() : new ItemStack(item);
    }

    /** JEI 和创造栏使用标准材料，排除同槽原位返还物；实际仪式按投入物的真实余额结算。 */
    public ItemStack baseResult() {
        final List<ItemStack> materials = new ArrayList<>();
        for (int i = 0; i < core.size(); i++) {
            final Item item = core.get(i);
            if (item == Items.AIR || remainders.get(new Slot(Area.CORE, i)) == item) {
                continue;
            }
            materials.add(displayIngredient(item));
        }
        for (int i = 0; i < outer.size(); i++) {
            final Item item = outer.get(i);
            if (item == Items.AIR || remainders.get(new Slot(Area.OUTER, i)) == item) {
                continue;
            }
            materials.add(displayIngredient(item));
        }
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

    public boolean matches(List<ItemStack> grid, List<ItemStack> ring) {
        if (shaped) {
            if (core.size() != grid.size()) return false;
            if (!matchesCoreExact(grid) && (this != DISORDER_STAR || !matchesCoreRotated(grid))) {
                return false;
            }
        } else if (!unordered(core, grid)) {
            return false;
        }
        return outerTag != null ? matchesTag(outerTag, outer.size(), ring) : unordered(outer, ring);
    }

    private boolean matchesCoreExact(List<ItemStack> grid) {
        for (int i = 0; i < grid.size(); i++) {
            if (grid.get(i).getItem() != core.get(i)) return false;
        }
        return true;
    }

    /** 允许 3×3 九宫格任意 90°/180°/270° 旋转匹配（用于无序之星的相邻 2 同辉锭 + 2 魂焰锭摆法）。 */
    private boolean matchesCoreRotated(List<ItemStack> grid) {
        if (grid.size() != 9) return false;
        final int[][] rotations = {
                {6, 3, 0, 7, 4, 1, 8, 5, 2},
                {8, 7, 6, 5, 4, 3, 2, 1, 0},
                {2, 5, 8, 1, 4, 7, 0, 3, 6}
        };
        for (int[] map : rotations) {
            boolean ok = true;
            for (int i = 0; i < 9; i++) {
                if (grid.get(map[i]).getItem() != core.get(i)) {
                    ok = false;
                    break;
                }
            }
            if (ok) return true;
        }
        return false;
    }

    private static boolean matchesTag(TagKey<Item> tag, int expectedCount, List<ItemStack> slots) {
        if (slots.size() != expectedCount) return false;
        for (ItemStack stack : slots) {
            if (stack.isEmpty() || !stack.is(tag)) return false;
        }
        return true;
    }

    private static boolean unordered(List<Item> required, List<ItemStack> slots) {
        List<Item> missing = new ArrayList<>();
        for (Item item : required) {
            if (item != Items.AIR) {
                missing.add(item);
            }
        }
        for (ItemStack stack : slots) {
            if (!stack.isEmpty() && !missing.remove(stack.getItem())) return false;
        }
        return missing.isEmpty();
    }
}
