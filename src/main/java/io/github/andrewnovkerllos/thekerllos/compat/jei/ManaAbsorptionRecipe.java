// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import java.util.List;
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
}
