// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.compat.jei;

import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.integration.xei.IngredientIO;
import com.lowdragmc.lowdraglib2.integration.xei.jei.ModularUIRecipeCategory;
import com.lowdragmc.lowdraglib2.utils.data.BlockInfo;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import dev.vfyjxf.taffy.style.FlexDirection;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoRegistry;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 基于 LDLib2 {@link ModularUIRecipeCategory} 与 {@link Scene} 的 JEI 多方块 3D 预览页：「虚无仪式阵」。
 * 支持鼠标拖拽旋转、滚轮缩放、悬停看方块名、按 R/U 查合成、逐层浏览以及底部 9 种材料汇总。
 */
public final class VoidRitualArrayCategory
        extends ModularUIRecipeCategory<VoidRitualArrayCategory.PreviewRecipe> {
    public static final RecipeType<PreviewRecipe> RECIPE_TYPE =
            RecipeType.create(TheKerllos.MODID, "void_ritual_array", PreviewRecipe.class);

    private static final int WIDTH = 176;
    private static final int HEIGHT = 168;
    private static final int SCENE_H = 122;
    private static final int BAR_H = 18;
    private static final int SLOT_SIZE = 18;
    private static final IGuiTexture SCENE_BG = new ColorRectTexture(0xFF141320);
    private static final IGuiTexture BUTTON_BG = new ColorBorderTexture(1, 0xFF5E6FC9);
    private static final IGuiTexture SLOT_BG = new ColorBorderTexture(1, 0xFF3E3B52);

    private final IDrawable icon;

    public VoidRitualArrayCategory(final IGuiHelper guiHelper) {
        super(VoidRitualArrayCategory::createPreviewUI);
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(DemoRegistry.DEMO_ITEM.get()));
    }

    /** 占位配方对象：本分类展示唯一的「虚无仪式阵」固定多方块结构。 */
    public record PreviewRecipe() {
        public static final PreviewRecipe INSTANCE = new PreviewRecipe();
    }

    @Override
    public RecipeType<PreviewRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.thekerllos.void_ritual_array");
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
        return HEIGHT;
    }

    private static ModularUI createPreviewUI(final PreviewRecipe ignored) {
        final TrackedDummyWorld world = new TrackedDummyWorld();
        final List<BlockPos> allPositions = new ArrayList<>(118);
        for (final VoidRitualArrayMultiblock.Entry entry : VoidRitualArrayMultiblock.entries()) {
            final BlockPos local = entry.localPos();
            world.addBlock(local, BlockInfo.fromBlockState(entry.previewState().get()));
            allPositions.add(local);
        }

        final UIElement root = new UIElement().layout(layout -> layout.width(WIDTH).height(HEIGHT));

        // 顶部 3D 场景视口
        final Scene scene = new Scene();
        scene.createScene(world)
                .setRenderedCore(allPositions)
                .useCacheBuffer()
                .setClipContext(ClipContext.Block.VISUAL, ClipContext.Fluid.NONE)
                .setDraggable(true)
                .setScalable(true)
                .setShowHoverBlockTips(true)
                .setAllowXEILookup(true)
                .setCenter(new Vector3f(4.5f, 3.0f, 4.5f))
                .setCameraYawAndPitch(25.0f, -35.0f)
                .setZoom(14.0f)
                .layout(layout -> layout.width(WIDTH).height(SCENE_H));
        scene.getStyle().backgroundTexture(SCENE_BG);
        root.addChild(scene);

        // 中部逐层预览控制栏：全部 / 上一层 / 下一层 + 当前层文本
        // layerIndex = -1 表示显示全部 7 层；0..6 表示仅显示对应层（y = 0..6）。
        final int[] layerState = {-1};
        final Label layerLabel = new Label();
        layerLabel.setText(layerText(-1));
        layerLabel.layout(layout -> layout.width(80).height(BAR_H).marginLeft(4));

        final Runnable refreshLayer = () -> {
            final int layer = layerState[0];
            layerLabel.setText(layerText(layer));
            if (layer < 0) {
                scene.setRenderedCore(allPositions);
            } else {
                final List<BlockPos> filtered = allPositions.stream()
                        .filter(p -> p.getY() == layer)
                        .toList();
                scene.setRenderedCore(filtered);
            }
            scene.needCompileCache();
        };

        final UIElement controlBar = new UIElement().layout(layout -> layout.width(WIDTH)
                .height(BAR_H)
                .marginTop(4)
                .flexDirection(FlexDirection.ROW));

        final Button allBtn = makeControlButton(Component.translatable("jei.thekerllos.void_ritual_array.all"), 32,
                event -> {
                    layerState[0] = -1;
                    refreshLayer.run();
                });
        final Button prevBtn = makeControlButton(Component.literal("-"), 22, event -> {
            layerState[0] = layerState[0] <= 0 ? VoidRitualArrayMultiblock.SIZE_Y - 1 : layerState[0] - 1;
            refreshLayer.run();
        });
        prevBtn.layout(layout -> layout.marginLeft(3));
        final Button nextBtn = makeControlButton(Component.literal("+"), 22, event -> {
            layerState[0] = layerState[0] < 0 || layerState[0] >= VoidRitualArrayMultiblock.SIZE_Y - 1
                    ? 0 : layerState[0] + 1;
            refreshLayer.run();
        });
        nextBtn.layout(layout -> layout.marginLeft(3));

        controlBar.addChild(allBtn);
        controlBar.addChild(prevBtn);
        controlBar.addChild(nextBtn);
        controlBar.addChild(layerLabel);
        root.addChild(controlBar);

        // 底部 9 种所需材料总览（9 × 18 = 162px，居中摆在 176px 宽内）
        final List<ItemStack> ingredients = VoidRitualArrayMultiblock.ingredients();
        final UIElement materialRow = new UIElement().layout(layout -> layout.width(WIDTH)
                .height(SLOT_SIZE)
                .marginTop(4)
                .flexDirection(FlexDirection.ROW));
        for (int i = 0; i < ingredients.size(); i++) {
            final ItemStack stack = ingredients.get(i);
            final IngredientIO io = stack.is(DemoRegistry.DEMO_ITEM.get())
                    ? IngredientIO.CATALYST : IngredientIO.INPUT;
            final int left = i == 0 ? (WIDTH - ingredients.size() * SLOT_SIZE) / 2 : 0;
            final ItemSlot slot = new ItemSlot().setItem(stack).xeiRecipeIngredient(io);
            slot.layout(layout -> layout.width(SLOT_SIZE).height(SLOT_SIZE).marginLeft(left));
            slot.getStyle().backgroundTexture(SLOT_BG);
            materialRow.addChild(slot);
        }
        root.addChild(materialRow);

        return new ModularUI(UI.of(root));
    }

    private static Button makeControlButton(final Component label, final int width,
                                            final com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener action) {
        final Button button = new Button().setText(label).setOnClick(action);
        button.layout(layout -> layout.width(width).height(BAR_H));
        button.getStyle().backgroundTexture(BUTTON_BG);
        return button;
    }

    private static Component layerText(final int layer) {
        if (layer < 0) {
            return Component.translatable("jei.thekerllos.void_ritual_array.layer_all",
                    VoidRitualArrayMultiblock.SIZE_Y);
        }
        return Component.translatable("jei.thekerllos.void_ritual_array.layer_single",
                layer + 1, VoidRitualArrayMultiblock.SIZE_Y);
    }
}
