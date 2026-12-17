// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;

import java.util.List;

/**
 * 虚无仪式阵 JEI 预览的 LDLib2 桥接类：仅在 {@code ModList.get().isLoaded("ldlib2")} 为真时
 * 由 {@link TheKerllosJeiPlugin} 调用，未装 LDLib2 时 JVM 不会加载本类及 {@link VoidRitualArrayCategory}。
 */
final class VoidRitualArrayJeiBridge {
    private VoidRitualArrayJeiBridge() {
    }

    static void registerCategories(final IRecipeCategoryRegistration registration) {
        for (boolean source : List.of(true, false)) {
            if (RitualRecipe.ALL.stream().anyMatch(recipe -> recipe.source() == source)) {
                registration.addRecipeCategories(new RitualCategory(registration.getJeiHelpers().getGuiHelper(), source));
            }
        }
        registration.addRecipeCategories(
                new VoidRitualArrayCategory(registration.getJeiHelpers().getGuiHelper()),
                new SourceRitualArrayCategory(registration.getJeiHelpers().getGuiHelper()),
                new VoidSacrificeCircleCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    static void registerRecipes(final IRecipeRegistration registration) {
        for (boolean source : List.of(true, false)) {
            var recipes = RitualRecipe.ALL.stream().filter(recipe -> recipe.source() == source).toList();
            if (!recipes.isEmpty()) registration.addRecipes(source ? RitualCategory.SOURCE : RitualCategory.VOID, recipes);
        }
        registration.addRecipes(VoidRitualArrayCategory.RECIPE_TYPE,
                List.of(VoidRitualArrayCategory.PreviewRecipe.INSTANCE));
        registration.addRecipes(SourceRitualArrayCategory.RECIPE_TYPE,
                List.of(SourceRitualArrayCategory.PreviewRecipe.INSTANCE));
        registration.addRecipes(VoidSacrificeCircleCategory.RECIPE_TYPE,
                List.of(VoidSacrificeCircleCategory.PreviewRecipe.INSTANCE));
    }

    static void registerRecipeCatalysts(final IRecipeCatalystRegistration registration) {
        for (boolean source : List.of(true, false)) {
            if (RitualRecipe.ALL.stream().anyMatch(recipe -> recipe.source() == source)) {
                registration.addRecipeCatalysts(source ? RitualCategory.SOURCE : RitualCategory.VOID,
                        source ? DemoRegistry.SOURCE_ITEM.get() : DemoRegistry.DEMO_ITEM.get(),
                        source ? TheKerllos.SOURCE_RITUAL_PEDESTAL_ITEM.get() : TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get(),
                        TheKerllos.GRAVITY_STAFF.get());
            }
        }
        registration.addRecipeCatalysts(VoidRitualArrayCategory.RECIPE_TYPE,
                DemoRegistry.DEMO_ITEM.get(),
                TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get());
        registration.addRecipeCatalysts(SourceRitualArrayCategory.RECIPE_TYPE,
                DemoRegistry.SOURCE_ITEM.get(),
                TheKerllos.SOURCE_RITUAL_PEDESTAL_ITEM.get());
        registration.addRecipeCatalysts(VoidSacrificeCircleCategory.RECIPE_TYPE,
                TheKerllos.VOID_SACRIFICE_ALTAR_ITEM.get(),
                TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get());
    }
}
