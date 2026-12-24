// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidStack;

/**
 * One JEI-visible "mana absorption" recipe: 1-3 items + an optional catalyst and a single mana
 * type go into the enrichment basin, producing one or more output items.
 *
 * <p>Recipes are hard-coded for now because the reactions live in
 * {@code SourceEnrichmentBasinBlockEntity}; once that becomes datapack-driven this list can be
 * filled from the recipe manager instead.</p>
 */
public record ManaAbsorptionRecipe(
        List<Ingredient> items,
        Ingredient catalyst,
        FluidStack mana,
        List<ItemStack> outputs,
        int ticks) {
    private static Ingredient filtered(final Ingredient ingredient, final Predicate<ItemStack> allowed) {
        return Ingredient.of(Arrays.stream(ingredient.getItems()).filter(allowed));
    }

    private static Ingredient input(final Item item) {
        return filtered(Ingredient.of(item), SourceEnrichmentBasinBlockEntity::acceptsInput);
    }

    /** JEI 注册时按当前标签构造原料，任一必需槽没有可用候选时隐藏整条配方。 */
    public static List<ManaAbsorptionRecipe> recipes() {
        final ItemStack frostSteel = SourceEnrichmentBasinBlockEntity.createFrostSteelIngot();
        final ItemStack charged = SourceEnrichmentBasinBlockEntity.createChargedDust();
        final ItemStack cauldron = SourceEnrichmentBasinBlockEntity.createCrystalCauldron();
        final ItemStack sapling = SourceEnrichmentBasinBlockEntity.createSourceSapling();
        return List.of(
                new ManaAbsorptionRecipe(
                        List.of(input(Items.GOLD_INGOT)), Ingredient.EMPTY,
                        new FluidStack(ManaFluids.SOURCE.source.get(), SourceEnrichmentBasinBlockEntity.CAPACITY),
                        List.of(SourceGildedIngotItem.infused(TheKerllos.SOURCE_GILDED_INGOT.get())), 5),
                new ManaAbsorptionRecipe(
                        List.of(input(TheKerllos.SOURCE_CRYSTAL.get())),
                        Ingredient.of(Items.SPONGE),
                        new FluidStack(ManaFluids.SOURCE.source.get(), SourceEnrichmentBasinBlockEntity.CAPACITY),
                        List.of(SourceEnrichmentBasinBlockEntity.createTidalCrystal()),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(input(Items.IRON_INGOT)),
                        Ingredient.of(TheKerllos.ICE_SHARD.get()),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.ALLOY_COST_MB),
                        List.of(frostSteel),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(input(TheKerllos.REDGLOW_MIXED_DUST.get())),
                        Ingredient.of(Items.REDSTONE_TORCH),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.CHARGE_DUST_COST_MB),
                        List.of(charged),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(input(Items.CAULDRON), input(Items.WATER_BUCKET)),
                        Ingredient.EMPTY,
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.CAULDRON_COST_MB),
                        // The empty bucket is a by-product; keep the JEI page focused on the cauldron.
                        List.of(cauldron),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(filtered(Ingredient.of(ItemTags.SAPLINGS), SourceEnrichmentBasinBlockEntity::isSaplingInput),
                                filtered(Ingredient.of(TheKerllosTags.SOURCE_SAPLING_REAGENTS),
                                        SourceEnrichmentBasinBlockEntity::isSaplingReagent)),
                        Ingredient.of(ItemTags.SAPLINGS),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.SOURCE_SAPLING_COST_MB),
                        List.of(sapling),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(input(Items.QUARTZ_PILLAR)),
                        Ingredient.of(TheKerllos.SOURCE_CRYSTAL.get()),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.SOURCE_BLOCK_INFUSE_COST_MB),
                        List.of(new ItemStack(TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get())),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(input(Items.STONE_BRICKS)),
                        Ingredient.of(TheKerllos.SOURCE_CRYSTAL.get()),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.SOURCE_BLOCK_INFUSE_COST_MB),
                        List.of(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get())),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(input(Items.CHISELED_STONE_BRICKS)),
                        Ingredient.of(TheKerllos.SOURCE_CRYSTAL.get()),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.SOURCE_BLOCK_INFUSE_COST_MB),
                        List.of(new ItemStack(TheKerllos.SOURCE_CHISELED_STONE_BRICKS_ITEM.get())),
                        5)).stream()
                .filter(recipe -> recipe.items().stream().noneMatch(Ingredient::isEmpty)
                        && recipe.outputs().stream().noneMatch(ItemStack::isEmpty))
                .toList();
    }
}
