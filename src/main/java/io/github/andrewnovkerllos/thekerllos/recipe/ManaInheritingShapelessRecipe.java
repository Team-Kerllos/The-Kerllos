// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.recipe;

import com.google.gson.JsonObject;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 魔力守恒无序合成配方：与原版 {@link ShapelessRecipe} 保持一致的匹配逻辑与 JEI/配方书兼容，
 * 额外汇总全部非空原料槽的四项魔力并按产物件数整除分摊；不可整除或超上限时拦截合成。
 */
public class ManaInheritingShapelessRecipe extends ShapelessRecipe {
    public ManaInheritingShapelessRecipe(final ResourceLocation id, final String group,
                                         final CraftingBookCategory category, final ItemStack result,
                                         final NonNullList<Ingredient> ingredients) {
        super(id, group, category, result, ingredients);
    }

    @Override
    public boolean matches(final CraftingContainer container, final Level level) {
        return super.matches(container, level)
                && !ManaConservation.assembleFromContainer(
                super.getResultItem(RegistryAccess.EMPTY), 0, container).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingContainer container, final RegistryAccess registryAccess) {
        return ManaConservation.assembleFromContainer(super.getResultItem(registryAccess), 0, container);
    }

    @Override
    public ItemStack getResultItem(final RegistryAccess registryAccess) {
        return ManaConservation.displayCraftingResult(super.getResultItem(registryAccess), getIngredients());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TheKerllos.MANA_INHERITING_SHAPELESS.get();
    }

    public static final class Serializer implements RecipeSerializer<ManaInheritingShapelessRecipe> {
        @Override
        public ManaInheritingShapelessRecipe fromJson(final ResourceLocation id, final JsonObject json) {
            return wrap(RecipeSerializer.SHAPELESS_RECIPE.fromJson(id, json));
        }

        @Override
        public @Nullable ManaInheritingShapelessRecipe fromNetwork(final ResourceLocation id,
                                                                   final FriendlyByteBuf buffer) {
            final ShapelessRecipe base = RecipeSerializer.SHAPELESS_RECIPE.fromNetwork(id, buffer);
            return base == null ? null : wrap(base);
        }

        @Override
        public void toNetwork(final FriendlyByteBuf buffer, final ManaInheritingShapelessRecipe recipe) {
            RecipeSerializer.SHAPELESS_RECIPE.toNetwork(buffer, recipe);
        }

        private static ManaInheritingShapelessRecipe wrap(final ShapelessRecipe base) {
            return new ManaInheritingShapelessRecipe(
                    base.getId(),
                    base.getGroup(),
                    base.category(),
                    base.getResultItem(RegistryAccess.EMPTY),
                    base.getIngredients());
        }
    }
}
