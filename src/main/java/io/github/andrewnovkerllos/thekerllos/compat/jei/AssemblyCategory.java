// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.recipe.AssemblyRecipe;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import static mezz.jei.api.recipe.RecipeIngredientRole.*;

final class AssemblyCategory implements IRecipeCategory<AssemblyRecipe> {
    static final RecipeType<AssemblyRecipe> TYPE = RecipeType.create(TheKerllos.MODID, "construct_assembly", AssemblyRecipe.class);
    private static final ResourceLocation PANEL = new ResourceLocation(TheKerllos.MODID,
            "textures/gui/construct_assembly_panel.png");
    private final IDrawable icon;
    private final IDrawable arrow;

    AssemblyCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(new ItemStack(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE_ITEM.get()));
        arrow = gui.getRecipeArrow();
    }

    private static final int OUTPUT_X = 165;
    private static final int OUTPUT_Y = 56;

    @Override public RecipeType<AssemblyRecipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.thekerllos.construct_assembly"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 210; }
    @Override public int getHeight() { return 132; }

    private static ItemStack sample(Item item) {
        if (item == TheKerllos.CONSTRUCTION_CORE.get()) return DissociatorBlockEntity.standardCore();
        if (item == TheKerllos.CONSTRUCTION_CRYSTAL.get()) return DissociatorBlockEntity.standardCrystal();
        if (item == TheKerllos.SOURCE_GILDED_INGOT.get()) return SourceGildedIngotItem.sample(item);
        return new ItemStack(item);
    }

    private static int coord(int offset) { return 56 + offset * 18; }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, AssemblyRecipe recipe, IFocusGroup focuses) {
        long[] mana = new long[4];
        for (int i = 0; i < 9; i++) {
            if (recipe.grid.get(i)==net.minecraft.world.item.Items.AIR) continue;
            var stack = sample(recipe.grid.get(i));
            builder.addSlot(INPUT, coord(i%3-1), coord(i/3-1)).addItemStack(stack);
            ManaConservation.addItemMana(mana, stack);
        }
        // 三相示例空西南，基座每角两单件和一双件，实际按总量无序匹配。
        for (int i=0; i<12; i++) {
            int corner = i/3, slot = i%3;
            int index, count = 1;
            if (recipe==AssemblyRecipe.THREE_PHASE) {
                if (corner==1) continue;
                index = (corner==0 ? 0 : corner-1)*3+slot;
            } else {
                index = slot==0 ? corner%2 : slot+1;
                if (slot==0) count = 2;
            }
            var offset = ConstructAssemblyArray.STANDS.get(i);
            var stack = sample(recipe.outer.get(index)).copyWithCount(count);
            builder.addSlot(INPUT,coord(offset.getX()),coord(offset.getZ())).addItemStack(stack);
            for (int n=0; n<count; n++) ManaConservation.addItemMana(mana,stack);
        }
        var staff = io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem.constructionSample();
        builder.addSlot(CATALYST, OUTPUT_X, 18).setStandardSlotBackground().addItemStack(staff);
        var sample = recipe.result(mana);
        builder.addSlot(OUTPUT,OUTPUT_X,OUTPUT_Y).setOutputSlotBackground()
                .addItemStack(sample.isEmpty() ? new ItemStack(recipe.product,recipe.count) : sample);
    }

    @Override public void draw(AssemblyRecipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
        for (int i = 0; i < 9; i++) {
            g.blit(PANEL, coord(i%3-1)-1, coord(i/3-1)-1, 59+i%3*20, 40+i/3*20, 18, 18, 1056, 888);
        }
        for (var offset : ConstructAssemblyArray.STANDS) {
            g.blit(PANEL, coord(offset.getX())-1, coord(offset.getZ())-1, 13, 12, 18, 18, 1056, 888);
        }
        arrow.draw(g, 133, OUTPUT_Y);
        var font = Minecraft.getInstance().font;
        var cost = Component.translatable("jei.thekerllos.construct_assembly.cost", recipe.cost);
        int textWidth = font.width(cost);
        int textX = Math.max(2, Math.min(OUTPUT_X + 8 - textWidth / 2, getWidth() - textWidth - 2));
        g.drawString(font, cost, textX, OUTPUT_Y + 28, 0x882727, false);
    }
}
