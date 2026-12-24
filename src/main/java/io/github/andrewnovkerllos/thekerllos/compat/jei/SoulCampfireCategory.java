// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.recipe.SoulCampfireCooking;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** JEI「营火摄魂」分类：展示灵魂营火烘烤铁锭产出魂焰锭。 */
final class SoulCampfireCategory implements IRecipeCategory<SoulCampfireCategory.Recipe> {
    static final RecipeType<Recipe> TYPE =
            RecipeType.create(TheKerllos.MODID, "soul_campfire", Recipe.class);

    private static final int WIDTH = 180;
    private final IDrawable icon;
    private final IDrawable arrow;

    record Recipe(ItemStack input, ItemStack output, int cookTicks) {
        static Recipe soulFlameIngot() {
            return new Recipe(new ItemStack(Items.IRON_INGOT),
                    new ItemStack(TheKerllos.SOUL_FLAME_INGOT.get()),
                    SoulCampfireCooking.COOK_TIME);
        }
    }

    SoulCampfireCategory(final IGuiHelper gui) {
        icon = gui.createDrawableItemStack(new ItemStack(Items.SOUL_CAMPFIRE));
        arrow = gui.getRecipeArrow();
    }

    @Override
    public RecipeType<Recipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.thekerllos.soul_campfire");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return 72;
    }

    @Override
    public void setRecipe(final IRecipeLayoutBuilder builder, final Recipe recipe, final IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 36, 22).setStandardSlotBackground()
                .addItemStack(recipe.input());
        builder.addSlot(RecipeIngredientRole.OUTPUT, 128, 22).setOutputSlotBackground()
                .addItemStack(recipe.output());
        builder.addSlot(RecipeIngredientRole.CATALYST, 82, 46).setStandardSlotBackground()
                .addItemStack(new ItemStack(Items.SOUL_CAMPFIRE));
    }

    @Override
    public void draw(final Recipe recipe, final IRecipeSlotsView slots, final GuiGraphics graphics,
                     final double mouseX, final double mouseY) {
        arrow.draw(graphics, (WIDTH - arrow.getWidth()) / 2, 22);
        final var font = Minecraft.getInstance().font;
        final var time = Component.translatable("jei.thekerllos.soul_campfire.time", recipe.cookTicks() / 20);
        graphics.drawString(font, time, (WIDTH - font.width(time)) / 2, 6, 0x1F5E70, false);
    }
}
