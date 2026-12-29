// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.recipe;

import com.google.gson.JsonObject;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;

import java.util.List;

/** 沿用原版切石机的配方格式，每次仅分配一个输入方块的实际魔力。 */
public final class ManaStonecuttingRecipe extends StonecutterRecipe {
    private ManaStonecuttingRecipe(StonecutterRecipe base) {
        super(base.getId(), base.getGroup(), base.getIngredients().get(0), base.getResultItem(RegistryAccess.EMPTY));
    }

    @Override public boolean matches(Container input, Level level) {
        return super.matches(input, level) && !assemble(input, RegistryAccess.EMPTY).isEmpty();
    }

    @Override public ItemStack assemble(Container input, RegistryAccess access) {
        return ManaConservation.assemble(getResultItem(access), 0, 0, List.of(input.getItem(0)));
    }

    @Override public RecipeSerializer<?> getSerializer() {
        return TheKerllos.MANA_STONECUTTING.get();
    }

    public static final class Serializer implements RecipeSerializer<ManaStonecuttingRecipe> {
        @Override public ManaStonecuttingRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new ManaStonecuttingRecipe(RecipeSerializer.STONECUTTER.fromJson(id, json));
        }

        @Override public ManaStonecuttingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            var recipe = RecipeSerializer.STONECUTTER.fromNetwork(id, buffer);
            return recipe == null ? null : new ManaStonecuttingRecipe(recipe);
        }

        @Override public void toNetwork(FriendlyByteBuf buffer, ManaStonecuttingRecipe recipe) {
            RecipeSerializer.STONECUTTER.toNetwork(buffer, recipe);
        }
    }
}
