// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;

/** JEI entry point: registers the "mana absorption" category and the basin as its catalyst. */
@JeiPlugin
public final class TheKerllosJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = new ResourceLocation(TheKerllos.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(final IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(
                new ManaAbsorptionCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(final IRecipeRegistration registration) {
        registration.addRecipes(ManaAbsorptionCategory.RECIPE_TYPE,
                ManaAbsorptionCategory.recipes());
    }

    @Override
    public void registerRecipeCatalysts(final IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(ManaAbsorptionCategory.RECIPE_TYPE,
                TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get());
    }
}
