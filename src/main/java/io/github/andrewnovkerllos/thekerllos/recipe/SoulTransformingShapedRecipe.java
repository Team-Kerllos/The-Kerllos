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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 灵魂转化的有序合成配方：与原版 {@link ShapedRecipe} 共享匹配逻辑与 JEI/配方书兼容，
 * 区别在于合成完成后，原格子处的灵魂沙转化为沙子、灵魂土转化为泥土。
 */
public class SoulTransformingShapedRecipe extends ShapedRecipe {
    public SoulTransformingShapedRecipe(final ResourceLocation id, final String group,
                                        final CraftingBookCategory category, final int width, final int height,
                                        final NonNullList<Ingredient> ingredients, final ItemStack result,
                                        final boolean showNotification) {
        super(id, group, category, width, height, ingredients, result, showNotification);
    }

    @Override
    public boolean matches(final CraftingContainer container, final Level level) {
        return super.matches(container, level)
                && !ManaConservation.assembleFromContainer(
                super.getResultItem(RegistryAccess.EMPTY), 0, container).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingContainer container, final RegistryAccess registryAccess) {
        // 含灵魂沙/灵魂土在内，网格全部原料的四项魔力均转入主产物虚无黑曜石，返还的沙子/泥土不带魔力。
        return ManaConservation.assembleFromContainer(super.getResultItem(registryAccess), 0, container);
    }

    @Override
    public ItemStack getResultItem(final RegistryAccess registryAccess) {
        return ManaConservation.displayCraftingResult(super.getResultItem(registryAccess), getIngredients());
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(final CraftingContainer container) {
        final NonNullList<ItemStack> remaining = NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < remaining.size(); i++) {
            final ItemStack item = container.getItem(i);
            if (item.is(Items.SOUL_SAND)) {
                remaining.set(i, new ItemStack(Items.SAND));
            } else if (item.is(Items.SOUL_SOIL)) {
                remaining.set(i, new ItemStack(Items.DIRT));
            } else if (item.hasCraftingRemainingItem()) {
                remaining.set(i, item.getCraftingRemainingItem());
            }
        }
        return remaining;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TheKerllos.SOUL_TRANSFORMING_SHAPED.get();
    }

    public static final class Serializer implements RecipeSerializer<SoulTransformingShapedRecipe> {
        @Override
        public SoulTransformingShapedRecipe fromJson(final ResourceLocation id, final JsonObject json) {
            return wrap(RecipeSerializer.SHAPED_RECIPE.fromJson(id, json));
        }

        @Override
        public @Nullable SoulTransformingShapedRecipe fromNetwork(final ResourceLocation id,
                                                                  final FriendlyByteBuf buffer) {
            final ShapedRecipe base = RecipeSerializer.SHAPED_RECIPE.fromNetwork(id, buffer);
            return base == null ? null : wrap(base);
        }

        @Override
        public void toNetwork(final FriendlyByteBuf buffer, final SoulTransformingShapedRecipe recipe) {
            RecipeSerializer.SHAPED_RECIPE.toNetwork(buffer, recipe);
        }

        private static SoulTransformingShapedRecipe wrap(final ShapedRecipe base) {
            return new SoulTransformingShapedRecipe(
                    base.getId(),
                    base.getGroup(),
                    base.category(),
                    base.getWidth(),
                    base.getHeight(),
                    base.getIngredients(),
                    base.getResultItem(RegistryAccess.EMPTY),
                    base.showNotification());
        }
    }
}
