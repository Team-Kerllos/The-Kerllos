// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.integration.xei.jei.ModularUIRecipeCategory;
import com.lowdragmc.lowdraglib2.utils.data.BlockInfo;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import java.util.ArrayList;

final class AssemblyArrayCategory extends ModularUIRecipeCategory<AssemblyArrayCategory.Preview> {
    record Preview() {
        static final Preview INSTANCE = new Preview();
    }

    static final RecipeType<Preview> TYPE = RecipeType.create(TheKerllos.MODID, "construct_assembly_array", Preview.class);
    private final IDrawable icon;

    AssemblyArrayCategory(IGuiHelper gui) {
        super(AssemblyArrayCategory::create);
        icon = gui.createDrawableItemStack(new ItemStack(TheKerllos.CONSTRUCT_ASSEMBLY_CORE_ITEM.get()));
    }

    @Override public RecipeType<Preview> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.thekerllos.construct_assembly_array"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 172; }

    private static ModularUI create(Preview ignored) {
        var world = new TrackedDummyWorld();
        var positions = new ArrayList<BlockPos>();
        for (var part : ConstructAssemblyArray.parts()) {
            if (ConstructAssemblyArray.optional(part)) continue;
            var local = part.offset().offset(7, 2, 7);
            world.addBlock(local, BlockInfo.fromBlockState(part.state()));
            positions.add(local);
        }
        return SourceRitualArrayCategory.preview(world, positions, ConstructAssemblyArray.ingredients(),
                TheKerllos.CONSTRUCT_ASSEMBLY_TABLE_ITEM.get(), 13, new Vector3f(7.5F, 6.5F, 7.5F),
                26, 108, 172, new ColorRectTexture(0xff211922), new ColorBorderTexture(1, 0xff964533));
    }
}
