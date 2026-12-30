// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.demo.RitualGrid;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import static mezz.jei.api.recipe.RecipeIngredientRole.*;

/** 只截取仪式台首帧的各个槽位。配方和行序直接使用服务端及菜单的定义。 */
final class RitualCategory implements IRecipeCategory<RitualRecipe> {
    static final RecipeType<RitualRecipe> SOURCE = RecipeType.create(TheKerllos.MODID, "source_ritual", RitualRecipe.class);
    static final RecipeType<RitualRecipe> VOID = RecipeType.create(TheKerllos.MODID, "void_ritual", RitualRecipe.class);
    private final boolean source;
    private final RitualGrid grid;
    private final ResourceLocation panel;
    private final IDrawable icon;
    private final IDrawable arrow;

    RitualCategory(IGuiHelper gui, boolean source) {
        this.source = source;
        grid = RitualGrid.of(source);
        panel = new ResourceLocation(TheKerllos.MODID, "textures/gui/"
                + (source ? "source_ritual_panel" : "demo_panel") + ".png");
        icon = gui.createDrawableItemStack(new ItemStack(source ? DemoRegistry.SOURCE_ITEM.get() : DemoRegistry.DEMO_ITEM.get()));
        arrow = gui.getRecipeArrow();
    }

    @Override public RecipeType<RitualRecipe> getRecipeType() { return source ? SOURCE : VOID; }
    @Override public Component getTitle() { return text(source ? "source" : "void"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 200; }
    @Override public int getHeight() { return source ? 104 : 151; }

    private int outputX() { return source ? 152 : 154; }
    private int outputY() { return source ? 44 : 61; }

    private static Component text(String name, Object... args) {
        return Component.translatable("jei.thekerllos.ritual." + name, args);
    }

    private int x(int column) {
        return (source ? 5 : 1) + column * RitualGrid.STEP_X;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RitualRecipe recipe, IFocusGroup focuses) {
        int core = 0, outer = 0;
        for (int row = 0; row < grid.columns(); row++) {
            for (int col = 0; col < grid.columns(); col++) {
                if (!grid.hasSlot(row, col)) continue;
                boolean inner = grid.inner(row, col);
                var list = inner ? recipe.core() : recipe.outer();
                int index = inner ? core++ : outer++;
                if (index < list.size() && list.get(index) != Items.AIR) {
                    var item = list.get(index);
                    var slot = builder.addSlot(INPUT, x(col) + 1, 4 + row * grid.stepY());
                    if (!inner && recipe.outerTag() != null) {
                        slot.addIngredients(Ingredient.of(recipe.outerTag()));
                    } else {
                        slot.addItemStack(RitualRecipe.displayIngredient(item));
                    }
                    var area = inner ? RitualRecipe.Area.CORE : RitualRecipe.Area.OUTER;
                    if (recipe.remainders().get(new RitualRecipe.Slot(area, index)) == item) {
                        slot.addRichTooltipCallback((slotView, tooltip) -> tooltip.add(
                                Component.translatable("jei.thekerllos.ritual.retained").withStyle(ChatFormatting.AQUA)));
                    }
                }
            }
        }
        builder.addSlot(OUTPUT, outputX(), outputY())
                .setOutputSlotBackground().addItemStack(recipe.baseResult());
    }

    @Override
    public void draw(RitualRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        for (int row = 0; row < grid.columns(); row++) {
            for (int col = 0; col < grid.columns(); col++) {
                if (grid.hasSlot(row, col)) {
                    graphics.blit(panel, x(col), 3 + row * grid.stepY(),
                            (float) (grid.x() + col * RitualGrid.STEP_X), (float) (grid.y() + row * grid.stepY()),
                            18, 18, 1936, 1998);
                }
            }
        }
        var font = Minecraft.getInstance().font;
        if (source) arrow.draw(graphics, 112, 44);
        int center = outputX() + 8;
        if (!recipe.shaped()) {
            var mode = text("unordered");
            graphics.drawString(font, mode, center - font.width(mode) / 2, source ? 21 : 29, 0x404040, false);
        }
        var cost = text(source ? "source_cost" : "void_cost", recipe.cost());
        int textWidth = font.width(cost);
        int textX = Math.max(2, Math.min(center - textWidth / 2, getWidth() - textWidth - 2));
        graphics.drawString(font, cost, textX, outputY() + 28, source ? 0x00634B : 0x252570, false);
    }
}
