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
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 魔力守恒高炉煅烧配方：仅在高炉中生效，继承原料携带的四项魔力并合并固有产魔。 */
public class ManaInheritingBlastingRecipe extends BlastingRecipe {
    public ManaInheritingBlastingRecipe(final ResourceLocation id, final String group,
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
        return ManaConservation.assemble(base, producedSource, 0, List.of(container.getItem(0)));
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TheKerllos.MANA_INHERITING_BLASTING.get();
    }

    public static final class Serializer implements RecipeSerializer<ManaInheritingBlastingRecipe> {
        @Override
        public ManaInheritingBlastingRecipe fromJson(final ResourceLocation id, final JsonObject json) {
            return wrap(RecipeSerializer.BLASTING_RECIPE.fromJson(id, json));
        }

        @Override
        public @Nullable ManaInheritingBlastingRecipe fromNetwork(final ResourceLocation id,
                                                                  final FriendlyByteBuf buffer) {
            final BlastingRecipe base = RecipeSerializer.BLASTING_RECIPE.fromNetwork(id, buffer);
            return base == null ? null : wrap(base);
        }

        @Override
        public void toNetwork(final FriendlyByteBuf buffer, final ManaInheritingBlastingRecipe recipe) {
            RecipeSerializer.BLASTING_RECIPE.toNetwork(buffer, recipe);
        }

        private static ManaInheritingBlastingRecipe wrap(final BlastingRecipe base) {
            return new ManaInheritingBlastingRecipe(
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
