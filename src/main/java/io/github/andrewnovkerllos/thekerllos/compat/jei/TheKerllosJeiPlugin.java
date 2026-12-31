// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.recipe.SoulSacrificeRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.IRecipeCategoryDecorator;
import io.github.andrewnovkerllos.thekerllos.client.AssemblyScreen;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraftforge.fml.ModList;

import java.util.List;

/** 注册富集池、荧红悬浊液流程和多方块预览。 */
@JeiPlugin
public final class TheKerllosJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = new ResourceLocation(TheKerllos.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        for (int x : new int[]{9, 129}) {
            registration.addRecipeClickArea(AssemblyScreen.class, x, 64, 38, 10,
                    AssemblyCategory.TYPE, AssemblyArrayCategory.TYPE);
        }
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        registration.addRecipeCategoryDecorator(RecipeTypes.CRAFTING, new SoulReturnNote());
    }

    private static final class SoulReturnNote implements IRecipeCategoryDecorator<CraftingRecipe> {
        private static final ResourceLocation RECIPE = new ResourceLocation(TheKerllos.MODID, "void_obsidian");

        // JEI 15 的工作台箭头位于 3×3 网格与产物之间，悬停箭头时仍保留说明提示。
        private static boolean hovered(double x, double y) {
            return x >= 55 && x < 90 && y >= 2 && y < 36;
        }

        @Override
        public void decorateTooltips(ITooltipBuilder tooltip, CraftingRecipe recipe,
                                     IRecipeCategory<CraftingRecipe> category, IRecipeSlotsView slots,
                                     double mouseX, double mouseY) {
            if (RECIPE.equals(recipe.getId()) && hovered(mouseX, mouseY)) {
                tooltip.add(Component.translatable("jei.thekerllos.soul_return.materials"));
                tooltip.add(Component.translatable("jei.thekerllos.soul_return.destination"));
            }
        }
    }

    @Override
    public void registerCategories(final IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new AssemblyCategory(gui),
                new AssemblyArrayCategory(gui),
                new WorldProcessCategory(gui, WorldProcessCategory.DISSOCIATION, TheKerllos.DISSOCIATOR_ITEM.get()),
                new WorldProcessCategory(gui, WorldProcessCategory.FUSION, TheKerllos.DISSOCIATOR_ITEM.get()),
                new ManaAbsorptionCategory(gui),
                new SoulSacrificeCategory(gui),
                new SoulCampfireCategory(gui),
                new WorldProcessCategory(gui, WorldProcessCategory.PRODUCTION, TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get()),
                new WorldProcessCategory(gui, WorldProcessCategory.PREPARATION, TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get()),
                new WorldProcessCategory(gui, WorldProcessCategory.CRYSTALLIZATION, TheKerllos.REDGLOW_CRYSTAL_BLOCK_ITEM.get()));
        if (ModList.get().isLoaded("ldlib2")) {
            VoidRitualArrayJeiBridge.registerCategories(registration);
        }
    }

    @Override
    public void registerRecipes(final IRecipeRegistration registration) {
        registration.addRecipes(AssemblyCategory.TYPE, List.of(io.github.andrewnovkerllos.thekerllos.recipe.AssemblyRecipe.values()));
        registration.addRecipes(AssemblyArrayCategory.TYPE, List.of(AssemblyArrayCategory.Preview.INSTANCE));
        registration.addRecipes(WorldProcessCategory.DISSOCIATION, WorldProcessCategory.dissociation());
        registration.addRecipes(WorldProcessCategory.FUSION, WorldProcessCategory.fusion());
        registration.addIngredientInfo(TheKerllos.CONSTRUCT_PORT_ITEM.get(),
                Component.translatable("jei.thekerllos.construct_port"));
        registration.addIngredientInfo(TheKerllos.CONFLUENCE_INGOT.get(),
                Component.translatable("jei.thekerllos.confluence_ingot"));
        registration.addIngredientInfo(TheKerllos.ABYSSAL_PEARL.get(),
                Component.translatable("jei.thekerllos.abyssal_pearl"));
        registration.addIngredientInfo(TheKerllos.VOID_SOUL_CRYSTAL.get(),
                Component.translatable("jei.thekerllos.void_soul_crystal"));
        registration.addIngredientInfo(TheKerllos.DISORDER_CRYSTAL.get(),
                Component.translatable("jei.thekerllos.disorder_crystal"));
        registration.addIngredientInfo(TheKerllos.DISORDER_PEARL.get(),
                Component.translatable("jei.thekerllos.disorder_pearl"));
        registration.addIngredientInfo(TheKerllos.ICE_SHARD.get(),
                Component.translatable("jei.thekerllos.ice_shard"));
        registration.addIngredientInfo(TheKerllos.MYSTIC_LEAF.get(),
                Component.translatable("jei.thekerllos.mystic_leaf"));
        registration.addIngredientInfo(TheKerllos.ISOMERIC_HONEYCOMB.get(),
                Component.translatable("jei.thekerllos.isomeric_honeycomb"));
        registration.addIngredientInfo(TheKerllos.FRUIT_CRUMB.get(),
                Component.translatable("jei.thekerllos.fruit_crumb"));
        registration.addIngredientInfo(TheKerllos.BRAVE_FRUIT_SLICE.get(),
                Component.translatable("jei.thekerllos.brave_fruit_slice"));
        registration.addIngredientInfo(TheKerllos.MANA_GATHERING_CRYSTAL_ITEM.get(),
                Component.translatable("jei.thekerllos.mana_gathering_crystal.1"),
                Component.translatable("jei.thekerllos.mana_gathering_crystal.2"));
        registration.addIngredientInfo(TheKerllos.GRAVITY_STAFF.get(),
                Component.translatable("jei.thekerllos.gravity_staff.1"),
                Component.translatable("jei.thekerllos.gravity_staff.2"),
                Component.translatable("jei.thekerllos.gravity_staff.3"),
                Component.translatable("jei.thekerllos.gravity_staff.4"),
                Component.translatable("jei.thekerllos.gravity_staff.5"));
        registration.addIngredientInfo(TheKerllos.HEART_OF_ANCIENT_PLANTS.get(),
                Component.translatable("jei.thekerllos.heart_of_ancient_plants"));
        registration.addRecipes(SoulSacrificeCategory.TYPE, List.of(SoulSacrificeRecipe.values()));
        registration.addRecipes(SoulCampfireCategory.TYPE, List.of(SoulCampfireCategory.Recipe.soulFlameIngot()));
        registration.addRecipes(ManaAbsorptionCategory.RECIPE_TYPE,
                ManaAbsorptionRecipe.recipes());
        registration.addRecipes(WorldProcessCategory.PRODUCTION, WorldProcessCategory.production());
        registration.addRecipes(WorldProcessCategory.PREPARATION, WorldProcessCategory.preparation());
        registration.addRecipes(WorldProcessCategory.CRYSTALLIZATION, WorldProcessCategory.crystallization());
        if (ModList.get().isLoaded("ldlib2")) {
            VoidRitualArrayJeiBridge.registerRecipes(registration);
        }
    }

    @Override
    public void registerRecipeCatalysts(final IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(AssemblyCategory.TYPE, TheKerllos.CONSTRUCT_ASSEMBLY_TABLE_ITEM.get(),
                TheKerllos.CONSTRUCT_PEDESTAL_ITEM.get(), TheKerllos.GRAVITY_STAFF.get());
        registration.addRecipeCatalysts(AssemblyArrayCategory.TYPE, TheKerllos.CONSTRUCT_ASSEMBLY_TABLE_ITEM.get(),
                TheKerllos.CONSTRUCT_PORT_ITEM.get(), TheKerllos.CONSTRUCT_ASSEMBLY_CORE_ITEM.get(),
                TheKerllos.CONSTRUCT_ASSEMBLY_PLATFORM_ITEM.get(),
                TheKerllos.CONSTRUCT_PEDESTAL_ITEM.get());
        registration.addRecipeCatalysts(WorldProcessCategory.DISSOCIATION, TheKerllos.DISSOCIATOR_ITEM.get());
        registration.addRecipeCatalysts(WorldProcessCategory.FUSION, TheKerllos.DISSOCIATOR_ITEM.get());
        registration.addRecipeCatalysts(SoulSacrificeCategory.TYPE,
                TheKerllos.VOID_SACRIFICE_ALTAR_ITEM.get(), TheKerllos.VOID_RITUAL_PEDESTAL_ITEM.get());
        registration.addRecipeCatalysts(SoulCampfireCategory.TYPE,
                net.minecraft.world.item.Items.SOUL_CAMPFIRE);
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
