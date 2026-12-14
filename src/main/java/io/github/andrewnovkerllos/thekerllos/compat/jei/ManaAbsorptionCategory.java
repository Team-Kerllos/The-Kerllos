// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import io.github.andrewnovkerllos.thekerllos.tags.TheKerllosTags;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;

/**
 * JEI recipe page for the enrichment basin, following {@code docs/jei/mana_absorption.md}:
 * an L-shaped panel (200 x 132) with input slots on top, a device silhouette with a fluid bar,
 * an optional catalyst slot under the arrow, and the product on the right. No text labels are
 * drawn; hovering the fluid bar shows the mana name and amount.
 */
public class ManaAbsorptionCategory implements IRecipeCategory<ManaAbsorptionRecipe> {
    public static final RecipeType<ManaAbsorptionRecipe> RECIPE_TYPE =
            RecipeType.create(TheKerllos.MODID, "mana_absorption", ManaAbsorptionRecipe.class);

    private static final int WIDTH = 200;
    private static final int HEIGHT = 132;

    private static final ResourceLocation SILHOUETTE = new ResourceLocation(TheKerllos.MODID,
            "textures/gui/mana_absorption_basin_silhouette.png");

    private static final int[] INPUT_X = {7, 27, 47};
    private static final int INPUT_Y = 8;
    private static final int ARROW_CENTER_X = 36;

    private static final int DEVICE_X = 18;
    private static final int DEVICE_Y = 52;
    private static final int DEVICE_W = 30;
    private static final int DEVICE_H = 39;

    private static final int FLUID_X = 27;
    private static final int FLUID_Y = 55;
    private static final int FLUID_W = 18;
    private static final int FLUID_H = 15;

    private static final int OUTPUT_X = 156;
    private static final int OUTPUT_Y = 53;

    private static final int CATALYST_X = 93;
    private static final int CATALYST_Y = 76;

    private static final int ARROW_COLOR = 0xFF6E6E6E;
    private static final int PANEL_COLOR = 0xFFC6C6C6;
    private static final int BORDER_COLOR = 0xFF18181C;

    private final IDrawable icon;
    private final IDrawable background;

    public ManaAbsorptionCategory(final IGuiHelper guiHelper) {
        this.icon = guiHelper.createDrawableItemStack(
                new ItemStack(TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get()));
        this.background = new PanelBackground();
    }

    /** The reactions currently implemented by the basin. */
    public static List<ManaAbsorptionRecipe> recipes() {
        final ItemStack charged = SourceEnrichmentBasinBlockEntity.createChargedDust();
        return List.of(
                new ManaAbsorptionRecipe(
                        List.of(Ingredient.of(Items.IRON_INGOT)),
                        Ingredient.of(TheKerllos.ICE_SHARD.get()),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.ALLOY_COST_MB),
                        List.of(new ItemStack(TheKerllos.FROST_STEEL_INGOT.get())),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(Ingredient.of(TheKerllos.REDGLOW_MIXED_DUST.get())),
                        Ingredient.of(Items.REDSTONE_TORCH),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.CHARGE_DUST_COST_MB),
                        List.of(charged),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(Ingredient.of(Items.CAULDRON), Ingredient.of(Items.WATER_BUCKET)),
                        Ingredient.EMPTY,
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.CAULDRON_COST_MB),
                        // The empty bucket is a by-product; keep the JEI page focused on the cauldron.
                        List.of(new ItemStack(TheKerllos.REDGLOW_SUSPENSION_CAULDRON_ITEM.get())),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(Ingredient.of(ItemTags.SAPLINGS), Ingredient.of(TheKerllosTags.SOURCE_SAPLING_REAGENTS)),
                        Ingredient.of(ItemTags.SAPLINGS),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.SOURCE_SAPLING_COST_MB),
                        List.of(new ItemStack(TheKerllos.SOURCE_SAPLING_ITEM.get())),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(Ingredient.of(Items.QUARTZ_PILLAR)),
                        Ingredient.of(TheKerllos.SOURCE_CRYSTAL.get()),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.SOURCE_BLOCK_INFUSE_COST_MB),
                        List.of(new ItemStack(TheKerllos.SOURCE_QUARTZ_PILLAR_ITEM.get())),
                        5),
                new ManaAbsorptionRecipe(
                        List.of(Ingredient.of(Items.STONE_BRICKS)),
                        Ingredient.of(TheKerllos.SOURCE_CRYSTAL.get()),
                        new FluidStack(ManaFluids.SOURCE.source.get(),
                                SourceEnrichmentBasinBlockEntity.SOURCE_BLOCK_INFUSE_COST_MB),
                        List.of(new ItemStack(TheKerllos.SOURCE_CRYSTAL_STONE_BRICKS_ITEM.get())),
                        5));
    }

    @Override
    public RecipeType<ManaAbsorptionRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.thekerllos.mana_absorption");
    }

    @Override
    public IDrawable getBackground() {
        return this.background;
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public boolean needsRecipeBorder() {
        return false;
    }

    @Override
    public void setRecipe(final IRecipeLayoutBuilder builder, final ManaAbsorptionRecipe recipe,
                          final IFocusGroup focuses) {
        final int inputs = Math.min(recipe.items().size(), INPUT_X.length);
        // Centre 1-2 inputs under the arrow; only a full row uses all three columns.
        final int rowWidth = inputs * 18 + Math.max(0, inputs - 1) * 2;
        final int left = ARROW_CENTER_X - rowWidth / 2;
        for (int i = 0; i < inputs; i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, left + i * 20, INPUT_Y)
                    .setStandardSlotBackground()
                    .addIngredients(recipe.items().get(i));
        }
        if (!recipe.catalyst().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.CATALYST, CATALYST_X, CATALYST_Y)
                    .setStandardSlotBackground()
                    .addIngredients(recipe.catalyst());
        }
        builder.addSlot(RecipeIngredientRole.INPUT, FLUID_X, FLUID_Y)
                .addFluidStack(recipe.mana().getFluid(), recipe.mana().getAmount())
                // Fill level is relative to the basin's real capacity, not the recipe amount.
                .setFluidRenderer(SourceEnrichmentBasinBlockEntity.CAPACITY, false, FLUID_W, FLUID_H)
                .addRichTooltipCallback((slotView, tooltip) -> {
                    tooltip.clear();
                    tooltip.add(Component.literal(
                            manaName(recipe.mana().getFluid()) + " " + recipe.mana().getAmount() + " mB"));
                });
        for (int i = 0; i < recipe.outputs().size(); i++) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X, OUTPUT_Y + i * 18)
                    .setOutputSlotBackground()
                    .addItemStack(recipe.outputs().get(i));
        }
    }

    @Override
    public void getTooltip(final ITooltipBuilder tooltip, final ManaAbsorptionRecipe recipe,
                           final IRecipeSlotsView slotsView, final double mouseX,
                           final double mouseY) {
        // The fluid bar sits inside the silhouette; its own slot tooltip must win there.
        final boolean overFluid = mouseX >= FLUID_X && mouseX < FLUID_X + FLUID_W
                && mouseY >= FLUID_Y && mouseY < FLUID_Y + FLUID_H;
        if (!overFluid && mouseX >= DEVICE_X && mouseX < DEVICE_X + DEVICE_W
                && mouseY >= DEVICE_Y && mouseY < DEVICE_Y + DEVICE_H) {
            tooltip.add(new ItemStack(TheKerllos.SOURCE_ENRICHMENT_BASIN_ITEM.get()).getHoverName());
        }
    }

    private static String manaName(final Fluid fluid) {
        if (fluid.isSame(ManaFluids.SOURCE.source.get())) {
            return ManaAttribute.MANA1.displayName();
        }
        if (fluid.isSame(ManaFluids.VOID.source.get())) {
            return ManaAttribute.MANA2.displayName();
        }
        if (fluid.isSame(ManaFluids.CONSTRUCT.source.get())) {
            return ManaAttribute.MANA3.displayName();
        }
        if (fluid.isSame(ManaFluids.FOURTH.source.get())) {
            return ManaAttribute.MANA4.displayName();
        }
        return fluid.getFluidType().getDescription().getString();
    }

    /** Light panel plus the fixed L-shaped arrows and the basin silhouette (drawn under slots). */
    private static final class PanelBackground implements IDrawable {
        @Override
        public int getWidth() {
            return WIDTH;
        }

        @Override
        public int getHeight() {
            return HEIGHT;
        }

        @Override
        public void draw(final GuiGraphics graphics, final int xOffset, final int yOffset) {
            graphics.fill(xOffset, yOffset, xOffset + WIDTH, yOffset + HEIGHT, PANEL_COLOR);
            graphics.fill(xOffset, yOffset, xOffset + WIDTH, yOffset + 1, BORDER_COLOR);
            graphics.fill(xOffset, yOffset + HEIGHT - 1, xOffset + WIDTH, yOffset + HEIGHT, BORDER_COLOR);
            graphics.fill(xOffset, yOffset, xOffset + 1, yOffset + HEIGHT, BORDER_COLOR);
            graphics.fill(xOffset + WIDTH - 1, yOffset, xOffset + WIDTH, yOffset + HEIGHT, BORDER_COLOR);

            drawVerticalArrow(graphics, xOffset, yOffset);
            drawHorizontalArrow(graphics, xOffset, yOffset);
            graphics.blit(SILHOUETTE, xOffset + DEVICE_X, yOffset + DEVICE_Y, 0,
                    0.0F, 0.0F, DEVICE_W, DEVICE_H, DEVICE_W, DEVICE_H);
        }

        private static void drawVerticalArrow(final GuiGraphics graphics, final int ox, final int oy) {
            // One pixel left of the slot-row centre, as requested against the basin mouth.
            final int cx = ARROW_CENTER_X - 1;
            graphics.fill(ox + cx - 1, oy + 30, ox + cx + 2, oy + 49, ARROW_COLOR);
            for (int i = 0; i <= 5; i++) {
                graphics.fill(ox + cx - 5 + i, oy + 49 + i, ox + cx + 6 - i, oy + 50 + i,
                        ARROW_COLOR);
            }
        }

        private static void drawHorizontalArrow(final GuiGraphics graphics, final int ox,
                                                final int oy) {
            final int cy = 62;
            // Leave breathing room to the basin (right edge x=47) and the output slot (x=156).
            graphics.fill(ox + 56, oy + cy - 1, ox + 142, oy + cy + 2, ARROW_COLOR);
            for (int i = 0; i <= 5; i++) {
                graphics.fill(ox + 142 + i, oy + cy - 5 + i, ox + 143 + i, oy + cy + 6 - i,
                        ARROW_COLOR);
            }
        }
    }
}
