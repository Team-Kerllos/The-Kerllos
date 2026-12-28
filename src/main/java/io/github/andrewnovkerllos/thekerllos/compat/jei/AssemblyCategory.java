// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.AssemblyEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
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

final class AssemblyCategory implements IRecipeCategory<AssemblyCategory.Trial> {
    enum Trial { THREE_PHASE }
    static final RecipeType<Trial> TYPE = RecipeType.create(TheKerllos.MODID, "construct_assembly", Trial.class);
    private static final ResourceLocation PANEL = new ResourceLocation(TheKerllos.MODID,
            "textures/gui/construct_assembly_panel.png");
    private final IDrawable icon;
    private final IDrawable arrow;

    AssemblyCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(new ItemStack(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE_ITEM.get()));
        arrow = gui.getRecipeArrow();
    }

    @Override public RecipeType<Trial> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.thekerllos.construct_assembly"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 180; }
    @Override public int getHeight() { return 151; }

    private static ItemStack sample(Item item) {
        if (item == TheKerllos.CONSTRUCTION_CORE.get()) return DissociatorBlockEntity.standardCore();
        if (item == TheKerllos.CONSTRUCTION_CRYSTAL.get()) return DissociatorBlockEntity.standardCrystal();
        if (item == TheKerllos.SOURCE_GILDED_INGOT.get()) return SourceGildedIngotItem.sample(item);
        if (item == TheKerllos.POWERED_REDGLOW_MIXED_DUST.get()) return SourceEnrichmentBasinBlockEntity.createChargedDust();
        return new ItemStack(item);
    }

    private static int coord(int offset) { return 55 + offset * 18; }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, Trial recipe, IFocusGroup focuses) {
        long[] mana = new long[4];
        for (int i = 0; i < 9; i++) {
            var stack = sample(AssemblyEntity.Recipe.GRID.get(i));
            builder.addSlot(INPUT, coord(i%3-1), coord(i/3-1)).addItemStack(stack);
            ManaConservation.addItemMana(mana, stack);
        }
        // 每角展示两件，留出拐点。实际配方对全阵无序匹配。
        for (int i = 0; i < AssemblyEntity.Recipe.OUTER.size(); i++) {
            var offset = ConstructAssemblyArray.STANDS.get(i/2*3 + 1 + i%2);
            var stack = sample(AssemblyEntity.Recipe.OUTER.get(i));
            builder.addSlot(INPUT, coord(offset.getX()), coord(offset.getZ())).addItemStack(stack);
            ManaConservation.addItemMana(mana, stack);
        }
        var staff = new ItemStack(TheKerllos.GRAVITY_STAFF.get());
        ManaStorage.set(ManaStorage.itemTag(staff), ManaAttribute.MANA1, 25);
        builder.addSlot(CATALYST, 148, 12).setStandardSlotBackground().addItemStack(staff);
        var result = new ItemStack(TheKerllos.THREE_PHASE_ETCHING_TABLE.get());
        var sample = ManaConservation.applyExact(result, mana);
        builder.addSlot(OUTPUT, 155, 55).setOutputSlotBackground().addItemStack(sample.isEmpty() ? result : sample);
    }

    @Override public void draw(Trial recipe, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
        for (int i = 0; i < 9; i++) {
            g.blit(PANEL, coord(i%3-1)-1, coord(i/3-1)-1, 59+i%3*20, 40+i/3*20, 18, 18, 1056, 888);
        }
        for (var offset : ConstructAssemblyArray.STANDS) {
            g.blit(PANEL, coord(offset.getX())-1, coord(offset.getZ())-1, 13, 12, 18, 18, 1056, 888);
        }
        arrow.draw(g, 127, 55);
        var font = Minecraft.getInstance().font;
        g.drawString(font, "本源杖启动", 131, 34, 0x14644b, false);
        g.drawString(font, "消耗魔力 0", 130, 90, 0x882727, false);
        g.drawString(font, "用时 " + AssemblyEntity.DURATION / 20 + " 秒", 134, 106, 0x404040, false);
        g.drawString(font, "装配完成后右键主台取件", 2, 135, 0x404040, false);
    }
}
