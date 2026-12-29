// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.recipe;

import io.github.andrewnovkerllos.thekerllos.block.ConstructionTankBlock;
import com.google.gson.JsonObject;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 魔力守恒有序合成配方：与原版 {@link ShapedRecipe} 保持一致的网格匹配与 JEI/配方书兼容，
 * 额外汇总全部非空原料槽的四项魔力（含固有本源）并按产物件数整除分摊；不可整除或超上限时拦截合成。
 */
public class ManaInheritingShapedRecipe extends ShapedRecipe {
    public ManaInheritingShapedRecipe(final ResourceLocation id, final String group,
                                      final CraftingBookCategory category, final int width, final int height,
                                      final NonNullList<Ingredient> ingredients, final ItemStack result,
                                      final boolean showNotification) {
        super(id, group, category, width, height, ingredients, result, showNotification);
    }

    @Override
    public boolean matches(final CraftingContainer container, final Level level) {
        return super.matches(container, level) && !assemble(container, RegistryAccess.EMPTY).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingContainer container, final RegistryAccess registryAccess) {
        if (super.getResultItem(registryAccess).is(TheKerllos.CONSTRUCTION_CORE.get())) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack crystal = container.getItem(i);
                if (crystal.is(TheKerllos.CONSTRUCTION_CRYSTAL.get())
                        && ManaStorage.get(ManaStorage.peekItemTag(crystal), ManaAttribute.MANA3)
                        < DissociatorBlockEntity.STANDARD) return ItemStack.EMPTY;
            }
        }
        ItemStack output = ManaConservation.assembleFromContainer(super.getResultItem(registryAccess), 0, container);
        int limit = ConstructionTankBlock.limit(output, ManaAttribute.MANA3);
        if (limit != Integer.MAX_VALUE && ManaStorage.get(ManaStorage.peekItemTag(output), ManaAttribute.MANA3) > limit) {
            return ItemStack.EMPTY;
        }
        return output;
    }

    @Override
    public ItemStack getResultItem(final RegistryAccess registryAccess) {
        if (super.getResultItem(registryAccess).is(TheKerllos.CONSTRUCTION_CORE.get())) {
            return DissociatorBlockEntity.standardCore();
        }
        ItemStack result = super.getResultItem(registryAccess);
        if (result.is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE_ITEM.get())
                || result.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE_ITEM.get())) {
            ItemStack sample = result.copy();
            int crystals = result.is(TheKerllos.CONSTRUCT_ASSEMBLY_CORE_ITEM.get()) ? 2 : 5;
            ManaStorage.set(ManaStorage.itemTag(sample), ManaAttribute.MANA3, crystals * DissociatorBlockEntity.STANDARD);
            return sample;
        }
        if (result.is(TheKerllos.CONSTRUCTION_TANK_ITEM.get())) {
            ItemStack tank = result.copy();
            ManaStorage.set(ManaStorage.itemTag(tank), ManaAttribute.MANA3, DissociatorBlockEntity.STANDARD);
            return tank;
        }
        return ManaConservation.displayCraftingResult(super.getResultItem(registryAccess), getIngredients());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TheKerllos.MANA_INHERITING_SHAPED.get();
    }

    public static final class Serializer implements RecipeSerializer<ManaInheritingShapedRecipe> {
        @Override
        public ManaInheritingShapedRecipe fromJson(final ResourceLocation id, final JsonObject json) {
            return wrap(RecipeSerializer.SHAPED_RECIPE.fromJson(id, json));
        }

        @Override
        public @Nullable ManaInheritingShapedRecipe fromNetwork(final ResourceLocation id,
                                                                final FriendlyByteBuf buffer) {
            final ShapedRecipe base = RecipeSerializer.SHAPED_RECIPE.fromNetwork(id, buffer);
            return base == null ? null : wrap(base);
        }

        @Override
        public void toNetwork(final FriendlyByteBuf buffer, final ManaInheritingShapedRecipe recipe) {
            RecipeSerializer.SHAPED_RECIPE.toNetwork(buffer, recipe);
        }

        private static ManaInheritingShapedRecipe wrap(final ShapedRecipe base) {
            return new ManaInheritingShapedRecipe(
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
