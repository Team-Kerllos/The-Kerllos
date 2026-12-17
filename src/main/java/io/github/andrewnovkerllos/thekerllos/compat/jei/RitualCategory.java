// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.demo.RitualCrafting;
import io.github.andrewnovkerllos.thekerllos.demo.RitualGrid;
import io.github.andrewnovkerllos.thekerllos.demo.RitualRecipe;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
    @Override public int getWidth() { return 180; }
    @Override public int getHeight() { return source ? 126 : 156; }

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
                    builder.addSlot(INPUT, x(col) + 1, 4 + row * grid.stepY())
                            .addItemStack(new ItemStack(list.get(index)));
                }
            }
        }
        builder.addSlot(OUTPUT, source ? 150 : 154, source ? 44 : 61)
                .setOutputSlotBackground().addItemStack(new ItemStack(recipe.result()));
        int bottom = getHeight() - 19;
        if (recipe.crystalsOnly()) {
            builder.addSlot(INPUT, 6, bottom).setStandardSlotBackground()
                    .addItemStack(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get(), 4));
        }
        ItemStack staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        ManaStorage.set(ManaStorage.itemTag(staff), source ? ManaAttribute.MANA1 : ManaAttribute.MANA2,
                RitualCrafting.STAFF_COST);
        builder.addSlot(CATALYST, 94, bottom).setStandardSlotBackground().addItemStack(staff)
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(text("start")));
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
        int bottom = getHeight() - 15;
        if (source) arrow.draw(graphics, 112, 44);
        int center = source ? 142 : 155;
        var mode = text(recipe.shaped() ? "shaped" : "unordered");
        graphics.drawString(font, mode, center - font.width(mode) / 2, source ? 21 : 29, 0x404040, false);
        var cost = text(source ? "source_cost" : "void_cost", recipe.cost());
        graphics.drawString(font, cost, source ? center - font.width(cost) / 2 : 4,
                source ? 76 : bottom, source ? 0x00634B : 0x252570, false);
        if (recipe.crystalsOnly()) graphics.drawString(font, text("corners"), 27, bottom, 0x404040, false);
        graphics.drawString(font, text("staff", RitualCrafting.STAFF_COST), 115, bottom, 0x404040, false);
    }
}
