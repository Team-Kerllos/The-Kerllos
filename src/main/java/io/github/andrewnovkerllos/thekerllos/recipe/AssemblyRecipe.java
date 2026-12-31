// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.recipe;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import java.util.Arrays;
import java.util.List;

public enum AssemblyRecipe {
    PEDESTAL(TheKerllos.ETCHING_PEDESTAL.get(),4,400,120,
            List.of(alloy(), Items.AIR, alloy(),
                    Items.POLISHED_DIORITE, Items.POLISHED_DIORITE, Items.POLISHED_DIORITE,
                    alloy(), Items.POLISHED_DIORITE, alloy()),
            List.of(Items.GOLD_NUGGET, Items.COPPER_INGOT, TheKerllos.DISORDER_PEARL.get(),
                    TheKerllos.CONSTRUCTION_CRYSTAL.get())),
    THREE_PHASE(TheKerllos.THREE_PHASE_ETCHING_TABLE.get(),1,8000,240,
            List.of(TheKerllos.MOLTEN_GOLD_INGOT.get(), TheKerllos.DISORDER_CRYSTAL.get(),
                    TheKerllos.MOLTEN_GOLD_INGOT.get(), alloy(), Items.CRAFTING_TABLE, alloy(),
                    alloy(), Items.GOLD_BLOCK, alloy()),
            List.of(TheKerllos.SOURCE_GILDED_INGOT.get(), TheKerllos.SOURCE_CRYSTAL.get(),
                    TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get(), TheKerllos.SOUL_FLAME_INGOT.get(),
                    TheKerllos.VOID_REACTION_CORE.get(), TheKerllos.VOID_OBSIDIAN_ITEM.get(),
                    alloy(), TheKerllos.CONSTRUCTION_CORE.get(), TheKerllos.CONSTRUCTION_CRYSTAL.get()));

    public static final int STAFF_COST = 5;
    public final Block product;
    public final int count, cost, duration;
    public final List<Item> grid, outer;

    AssemblyRecipe(Block product, int count, int cost, int duration, List<Item> grid, List<Item> outer) {
        this.product = product;
        this.count = count;
        this.cost = cost;
        this.duration = duration;
        this.grid = grid;
        this.outer = outer;
    }

    private static Item alloy() { return TheKerllos.DIORITE_ALLOY_INGOT.get(); }

    public ItemStack result(long[] mana) {
        var totals = mana.clone();
        totals[ManaAttribute.MANA3.ordinal()] += cost;
        return ManaConservation.applyExact(new ItemStack(product,count),totals);
    }

    public record Plan(AssemblyRecipe recipe, int corner, int[] take, ItemStack output) {}

    // 置物台顺序为西北、西南、东北、东南；光束按西北、东北、东南、西南顺时针排序。
    private static final int[] CLOCKWISE = {0,3,1,2};

    /** 八核按顺时针排列，每角两核。-1 关闭，0、1、2 依次为本源、虚无、衍构。 */
    public static int inwardChannel(int core, int emptyCorner) {
        return ((core/2-emptyCorner+4)%4)-1;
    }

    public Plan match(AssemblyEntity table) {
        long[] totals = new long[4];
        for (int i=0; i<9; i++) {
            var s = table.items.getItem(i);
            if (grid.get(i)==Items.AIR) {
                if (!s.isEmpty()) return null;
            } else {
                if (!s.is(grid.get(i))) return null;
                ManaConservation.addItemMana(totals,s);
            }
        }
        int[] missing = new int[outer.size()], take = new int[12];
        Arrays.fill(missing,this==PEDESTAL ? 4 : 1);
        int mask = 0;
        for (int i=0; i<12; i++) {
            var stand = table.stand(i);
            if (stand==null) return null;
            var s = stand.items.getItem(0);
            if (s.isEmpty()) continue;
            int k = outer.indexOf(s.getItem());
            if (k<0 || (this==THREE_PHASE && missing[k]==0)) return null;
            mask |= 1 << CLOCKWISE[i/3];
            take[i] = Math.min(s.getCount(),missing[k]);
            missing[k] -= take[i];
            for (int j=0; j<take[i]; j++) ManaConservation.addItemMana(totals,s);
        }
        for (int n : missing) if (n!=0) return null;
        if (this==THREE_PHASE && Integer.bitCount(mask)!=3) return null;
        var output = result(totals);
        int corner = this==THREE_PHASE ? Integer.numberOfTrailingZeros(15 ^ mask) : -1;
        return output.isEmpty() ? null : new Plan(this,corner,take,output);
    }
}
