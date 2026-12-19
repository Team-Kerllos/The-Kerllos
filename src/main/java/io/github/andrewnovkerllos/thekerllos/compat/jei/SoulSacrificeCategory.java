// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.recipe.SoulSacrificeRecipe;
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

final class SoulSacrificeCategory implements IRecipeCategory<SoulSacrificeRecipe> {
    static final RecipeType<SoulSacrificeRecipe> TYPE =
            RecipeType.create(TheKerllos.MODID, "soul_sacrifice", SoulSacrificeRecipe.class);

    private static final int WIDTH = 180;
    private final IDrawable icon;
    private final IDrawable arrow;

    SoulSacrificeCategory(final IGuiHelper gui) {
        icon = gui.createDrawableItemStack(new ItemStack(TheKerllos.VOID_SACRIFICE_ALTAR_ITEM.get()));
        arrow = gui.getRecipeArrow();
    }

    @Override
    public RecipeType<SoulSacrificeRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.thekerllos.soul_sacrifice");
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
        return 124;
    }

    @Override
    public void setRecipe(final IRecipeLayoutBuilder builder, final SoulSacrificeRecipe recipe,
                          final IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 36, 31).setStandardSlotBackground()
                .addItemStack(recipe.input());
        builder.addSlot(RecipeIngredientRole.OUTPUT, 128, 31).setOutputSlotBackground()
                .addItemStack(recipe.output());
        builder.addSlot(RecipeIngredientRole.CATALYST, 82, 54).setStandardSlotBackground()
                .addItemStack(new ItemStack(TheKerllos.VOID_REACTION_CORE.get()));
    }

    @Override
    public void draw(final SoulSacrificeRecipe recipe, final IRecipeSlotsView slots, final GuiGraphics graphics,
                     final double mouseX, final double mouseY) {
        arrow.draw(graphics, (WIDTH - arrow.getWidth()) / 2, 31);
        drawCentered(graphics, recipe.soulExpectation(), 8, 0x38306E);
        drawCentered(graphics, Component.translatable("jei.thekerllos.soul_sacrifice.trigger",
                SoulSacrificeRecipe.PEDESTAL_RADIUS), 75, 0x404040);
        drawCentered(graphics, Component.translatable("jei.thekerllos.soul_sacrifice.bootstrap"), 99, 0x404040);
    }

    private static void drawCentered(final GuiGraphics graphics, final Component text, int y, final int color) {
        var font = Minecraft.getInstance().font;
        for (var line : font.split(text, WIDTH - 12)) {
            graphics.drawString(font, line, (WIDTH - font.width(line)) / 2, y, color, false);
            y += font.lineHeight;
        }
    }
}
