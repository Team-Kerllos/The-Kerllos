// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.RedglowSuspensionBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import io.github.andrewnovkerllos.thekerllos.fluid.ManaFluids;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidType;

import static mezz.jei.api.recipe.RecipeIngredientRole.*;

/** 非工作台流程共用一行材料、箭头、产物，下方说明世界交互条件。 */
final class WorldProcessCategory implements IRecipeCategory<WorldProcessCategory.Step> {
    record Step(Component note, Consumer<IRecipeLayoutBuilder> slots) {}

    static final RecipeType<Step> PRODUCTION = type("source_production");
    static final RecipeType<Step> DISSOCIATION = type("dissociation");
    static final RecipeType<Step> FUSION = type("crystal_fusion");
    static final RecipeType<Step> PREPARATION = type("redglow_preparation");
    static final RecipeType<Step> CRYSTALLIZATION = type("redglow_crystallization");

    private static RecipeType<Step> type(String id) {
        return RecipeType.create(TheKerllos.MODID, id, Step.class);
    }

    private static final int WIDTH = 180;
    private static final int HEIGHT = 72;
    private static final int SLOT_Y = 6;
    private static final int DEFAULT_ARROW_X = 88;
    private static final int DEFAULT_OUTPUT_X = 136;
    // 本源魔力生产页为单输入槽（18px）+ 箭头（22px）+ 输出槽（26px），按 12px 等间距整体居中于 180px 宽：
    // 左边距 45 | 输入框 [45..63] (槽 x=46) | 间距 12 | 箭头 [75..97] | 间距 12 | 输出框 [109..135] (槽 x=114) | 右边距 45
    private static final int PRODUCTION_INPUT_X = 46;
    private static final int PRODUCTION_ARROW_X = 75;
    private static final int PRODUCTION_OUTPUT_X = 114;

    private final RecipeType<Step> type;
    private final IDrawable icon;
    private final IDrawable arrow;

    WorldProcessCategory(IGuiHelper gui, RecipeType<Step> type, Item icon) {
        this.type = type;
        this.icon = gui.createDrawableItemStack(new ItemStack(icon));
        this.arrow = gui.getRecipeArrow();
    }

    @Override public RecipeType<Step> getRecipeType() { return type; }
    @Override public Component getTitle() { return text(type.getUid().getPath()); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Step step, IFocusGroup focuses) {
        step.slots().accept(builder);
    }

    @Override
    public void draw(Step step, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        arrow.draw(graphics, type == PRODUCTION || type == DISSOCIATION ? PRODUCTION_ARROW_X : DEFAULT_ARROW_X, SLOT_Y);
        graphics.drawWordWrap(Minecraft.getInstance().font, step.note(), 4, 30, getWidth() - 8, 0x404040);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("jei.thekerllos." + key, args);
    }

    private static void fluidOutput(IRecipeLayoutBuilder builder, int x, Fluid fluid, int amount) {
        builder.addSlot(OUTPUT, x, SLOT_Y).setOutputSlotBackground()
                .addFluidStack(fluid, amount).setFluidRenderer(amount, false, 16, 16);
    }

    private static Step feed(Ingredient ingredient, int amount, String key) {
        return new Step(text(key, amount), builder -> {
            builder.addSlot(INPUT, PRODUCTION_INPUT_X, SLOT_Y).setStandardSlotBackground().addIngredients(ingredient);
            fluidOutput(builder, PRODUCTION_OUTPUT_X, ManaFluids.SOURCE.source.get(), amount);
        });
    }

    static List<Step> dissociation() {
        return DissociatorBlockEntity.FEEDS.stream().map(feed ->
                new Step(text("dissociate_note", feed.amount()), builder -> {
                    builder.addSlot(INPUT, PRODUCTION_INPUT_X, SLOT_Y).setStandardSlotBackground()
                            .addIngredients(Ingredient.of(feed.items().toArray(Item[]::new)));
                    fluidOutput(builder, PRODUCTION_OUTPUT_X, ManaFluids.CONSTRUCT.source.get(), feed.amount());
                })).toList();
    }

    static List<Step> fusion() {
        return List.of(new Step(text("fusion_note"), builder -> {
            builder.addSlot(INPUT, 11, SLOT_Y).setStandardSlotBackground()
                    .addItemStack(new ItemStack(TheKerllos.SOURCE_CRYSTAL.get()));
            builder.addSlot(INPUT, 34, SLOT_Y).setStandardSlotBackground()
                    .addItemStack(new ItemStack(TheKerllos.REDGLOW_MIXED_DUST.get()));
            builder.addSlot(INPUT, 57, SLOT_Y).setStandardSlotBackground()
                    .addFluidStack(ManaFluids.CONSTRUCT.source.get(), DissociatorBlockEntity.COST)
                    .setFluidRenderer(DissociatorBlockEntity.COST, false, 16, 16);
            builder.addSlot(OUTPUT, DEFAULT_OUTPUT_X, SLOT_Y).setOutputSlotBackground()
                    .addItemStack(DissociatorBlockEntity.standardCrystal());
        }));
    }

    static List<Step> production() {
        List<Step> steps = new ArrayList<>();
        Item shard = TheKerllos.ICE_SHARD.get();
        Item crystal = TheKerllos.SOURCE_CRYSTAL.get();
        if (SourceEnrichmentBasinBlockEntity.acceptsInput(shard.getDefaultInstance())) {
            steps.add(feed(Ingredient.of(shard), SourceEnrichmentBasinBlockEntity.ICE_SHARD_MB, "fixed_feed"));
        }
        if (SourceEnrichmentBasinBlockEntity.acceptsInput(crystal.getDefaultInstance())) {
            steps.add(feed(Ingredient.of(crystal), SourceEnrichmentBasinBlockEntity.SOURCE_CRYSTAL_MB, "fixed_feed"));
        }
        // 仅列出富集池实际接受的堆肥物，避免把其他模组的固定投料重复计为堆肥物。
        Ingredient compost = Ingredient.of(ComposterBlock.COMPOSTABLES.keySet().stream()
                .map(item -> new ItemStack(item))
                .filter(SourceEnrichmentBasinBlockEntity::isCompostableFeed));
        if (!compost.isEmpty()) {
            steps.add(feed(compost, SourceEnrichmentBasinBlockEntity.COMPOSTABLE_MB, "compost_feed"));
        }
        return steps;
    }

    // 桶和所装流体在同一槽轮换，按任一形态都能查询用途。
    private static void bucketOrFluid(IRecipeLayoutBuilder builder, int x, Fluid fluid) {
        builder.addSlot(INPUT, x, 6).setStandardSlotBackground()
                .addItemStack(new ItemStack(fluid.getBucket())).addFluidStack(fluid, FluidType.BUCKET_VOLUME);
    }

    static List<Step> preparation() {
        Fluid suspension = ManaFluids.REDGLOW_SUSPENSION.source.get();
        int capacity = SourceCrystalCauldronBlockEntity.CAPACITY;
        return List.of(
                new Step(text("mix", SourceEnrichmentBasinBlockEntity.CHARGED_DUST_MANA), builder -> {
                    bucketOrFluid(builder, 18, Fluids.WATER);
                    builder.addSlot(INPUT, 40, 6).setStandardSlotBackground().addItemStack(new ItemStack(Items.SLIME_BALL));
                    builder.addSlot(INPUT, 62, 6).setStandardSlotBackground()
                            .addItemStack(SourceEnrichmentBasinBlockEntity.createChargedDust());
                    fluidOutput(builder, DEFAULT_OUTPUT_X, suspension, capacity);
                }),
                new Step(text("collect", capacity), builder -> {
                    builder.addSlot(INPUT, 29, 6).setStandardSlotBackground()
                            .addFluidStack(suspension, capacity).setFluidRenderer(capacity, false, 16, 16);
                    builder.addSlot(INPUT, 51, 6).setStandardSlotBackground().addItemStack(new ItemStack(Items.BUCKET));
                    builder.addSlot(OUTPUT, 136, 6).setOutputSlotBackground()
                            .addItemStack(new ItemStack(TheKerllos.REDGLOW_SUSPENSION_BUCKET.get()));
                }));
    }

    static List<Step> crystallization() {
        Item crystal = TheKerllos.REDGLOW_CRYSTAL_BLOCK_ITEM.get();
        return List.of(
                new Step(text("crystallize", RedglowSuspensionBlock.CHAIN_DELAY_TICKS), builder -> {
                    bucketOrFluid(builder, 29, ManaFluids.REDGLOW_SUSPENSION.source.get());
                    builder.addSlot(CATALYST, 51, 6).setStandardSlotBackground()
                            .addIngredients(Ingredient.of(Items.ICE, Items.PACKED_ICE, Items.BLUE_ICE, Items.MAGMA_BLOCK));
                    builder.addSlot(OUTPUT, 136, 6).setOutputSlotBackground().addItemStack(new ItemStack(crystal));
                }),
                new Step(text("mine_crystal"), builder -> {
                    builder.addSlot(INPUT, 40, 6).setStandardSlotBackground().addItemStack(new ItemStack(crystal));
                    builder.addSlot(OUTPUT, 136, 6).setOutputSlotBackground().addItemStack(new ItemStack(crystal));
                }));
    }
}
