// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.recipe;

import com.google.gson.JsonObject;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.SourceCarrier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 魔力守恒熔炉烧炼配方：普通原料产出无冗余 NBT 的产物（依赖固有本源），
 * 原料带附加魔力时按产出数量整除分摊并与固有产魔合并；不可整除或超上限时拦截烧炼。
 */
public class ManaInheritingSmeltingRecipe extends SmeltingRecipe {
    public ManaInheritingSmeltingRecipe(final ResourceLocation id, final String group,
                                        final CookingBookCategory category, final Ingredient ingredient,
                                        final ItemStack result, final float experience, final int cookingTime) {
        super(id, group, category, ingredient, result, experience, cookingTime);
    }

    @Override
    public boolean matches(final Container container, final Level level) {
        return super.matches(container, level) && !assembleInput(container, RegistryAccess.EMPTY).isEmpty();
    }

    @Override
    public ItemStack assemble(final Container container, final RegistryAccess registryAccess) {
        final ItemStack assembled = assembleInput(container, registryAccess);
        return ManaConservation.fitsFurnaceOutput(container, assembled) ? assembled : ItemStack.EMPTY;
    }

    private ItemStack assembleInput(final Container container, final RegistryAccess registryAccess) {
        final ItemStack base = super.getResultItem(registryAccess);
        if (base.isEmpty()) {
            return ItemStack.EMPTY;
        }
        final int producedSource = base.getCount() * SourceCarrier.inherentSource(base.getItem());
        return ManaConservation.assemble(base, producedSource, 0, java.util.List.of(container.getItem(0)));
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TheKerllos.MANA_INHERITING_SMELTING.get();
    }

    public static final class Serializer implements RecipeSerializer<ManaInheritingSmeltingRecipe> {
        @Override
        public ManaInheritingSmeltingRecipe fromJson(final ResourceLocation id, final JsonObject json) {
            return wrap(RecipeSerializer.SMELTING_RECIPE.fromJson(id, json));
        }

        @Override
        public @Nullable ManaInheritingSmeltingRecipe fromNetwork(final ResourceLocation id,
                                                                  final FriendlyByteBuf buffer) {
            final SmeltingRecipe base = RecipeSerializer.SMELTING_RECIPE.fromNetwork(id, buffer);
            return base == null ? null : wrap(base);
        }

        @Override
        public void toNetwork(final FriendlyByteBuf buffer, final ManaInheritingSmeltingRecipe recipe) {
            RecipeSerializer.SMELTING_RECIPE.toNetwork(buffer, recipe);
        }

        private static ManaInheritingSmeltingRecipe wrap(final SmeltingRecipe base) {
            return new ManaInheritingSmeltingRecipe(
                    base.getId(),
                    base.getGroup(),
                    base.category(),
                    base.getIngredients().get(0),
                    base.getResultItem(RegistryAccess.EMPTY),
                    base.getExperience(),
                    base.getCookingTime());
        }
    }
}
