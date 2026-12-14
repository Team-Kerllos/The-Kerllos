// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

/** 注册富集池、荧红悬浊液流程和多方块预览。 */
@JeiPlugin
public final class TheKerllosJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = new ResourceLocation(TheKerllos.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(final IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new ManaAbsorptionCategory(gui),
                new WorldProcessCategory(gui, WorldProcessCategory.PRODUCTION, TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get()),
                new WorldProcessCategory(gui, WorldProcessCategory.PREPARATION, TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get()),
                new WorldProcessCategory(gui, WorldProcessCategory.CRYSTALLIZATION, TheKerllos.REDGLOW_CRYSTAL_BLOCK_ITEM.get()));
        if (ModList.get().isLoaded("ldlib2")) {
            VoidRitualArrayJeiBridge.registerCategories(registration);
        }
    }

    @Override
    public void registerRecipes(final IRecipeRegistration registration) {
        registration.addRecipes(ManaAbsorptionCategory.RECIPE_TYPE,
                ManaAbsorptionCategory.recipes());
        registration.addRecipes(WorldProcessCategory.PRODUCTION, WorldProcessCategory.production());
        registration.addRecipes(WorldProcessCategory.PREPARATION, WorldProcessCategory.preparation());
        registration.addRecipes(WorldProcessCategory.CRYSTALLIZATION, WorldProcessCategory.crystallization());
        if (ModList.get().isLoaded("ldlib2")) {
            VoidRitualArrayJeiBridge.registerRecipes(registration);
        }
    }

    @Override
    public void registerRecipeCatalysts(final IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(ManaAbsorptionCategory.RECIPE_TYPE,
                TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get());
        registration.addRecipeCatalysts(WorldProcessCategory.PRODUCTION,
                TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get());
        registration.addRecipeCatalysts(WorldProcessCategory.PREPARATION,
                TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get());
        if (ModList.get().isLoaded("ldlib2")) {
            VoidRitualArrayJeiBridge.registerRecipeCatalysts(registration);
        }
    }
}
