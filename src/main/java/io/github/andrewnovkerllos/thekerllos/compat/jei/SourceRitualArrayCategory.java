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
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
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
 * 基于 LDLib2 {@link ModularUIRecipeCategory} 与 {@link Scene} 的 JEI 多方块 3D 预览页：「本源仪式阵」。
 * 支持鼠标拖拽旋转、滚轮缩放、悬停看方块名、按 R/U 查合成、逐层浏览（1～9 层）以及底部 8 种材料汇总。
 */
public final class SourceRitualArrayCategory
        extends ModularUIRecipeCategory<SourceRitualArrayCategory.PreviewRecipe> {
    public static final RecipeType<PreviewRecipe> RECIPE_TYPE =
            RecipeType.create(TheKerllos.MODID, "source_ritual_array", PreviewRecipe.class);

    private static final int WIDTH = 176;
    private static final int HEIGHT = 168;
    private static final int SCENE_H = 122;
    private static final int BAR_H = 18;
    private static final int SLOT_SIZE = 18;
    private static final IGuiTexture SCENE_BG = new ColorRectTexture(0xFF0E1B18);
    private static final IGuiTexture BUTTON_BG = new ColorBorderTexture(1, 0xFF22E2A2);
    private static final IGuiTexture SLOT_BG = new ColorBorderTexture(1, 0xFF234D42);

    private final IDrawable icon;

    public SourceRitualArrayCategory(final IGuiHelper guiHelper) {
        super(SourceRitualArrayCategory::createPreviewUI);
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(DemoRegistry.SOURCE_ITEM.get()));
    }

    /** 占位配方对象：本分类展示唯一的「本源仪式阵」固定多方块结构。 */
    public record PreviewRecipe() {
        public static final PreviewRecipe INSTANCE = new PreviewRecipe();
    }

    @Override
    public RecipeType<PreviewRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.thekerllos.source_ritual_array");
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
        final List<BlockPos> allPositions = new ArrayList<>(246);
        for (final SourceRitualArrayMultiblock.Entry entry : SourceRitualArrayMultiblock.entries()) {
            final BlockPos local = entry.localPos();
            world.addBlock(local, BlockInfo.fromBlockState(entry.previewState().get()));
            allPositions.add(local);
        }

        return preview(world, allPositions, SourceRitualArrayMultiblock.ingredients(), DemoRegistry.SOURCE_ITEM.get(),
                SourceRitualArrayMultiblock.SIZE_Y, new Vector3f(5.5f, 4.5f, 5.5f), 18.0f, SCENE_H, HEIGHT, SCENE_BG, SLOT_BG);
    }

    static ModularUI preview(TrackedDummyWorld world, List<BlockPos> allPositions, List<ItemStack> ingredients,
                             net.minecraft.world.item.Item catalyst, int layers, Vector3f center, float zoom,
                             int sceneHeight, int height, IGuiTexture sceneBg, IGuiTexture slotBg) {
        final UIElement root = new UIElement().layout(layout -> layout.width(WIDTH).height(height));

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
                .setCenter(center)
                .setCameraYawAndPitch(25.0f, -35.0f)
                .setZoom(zoom)
                .layout(layout -> layout.width(WIDTH).height(sceneHeight));
        scene.getStyle().backgroundTexture(sceneBg);
        root.addChild(scene);

        // 中部逐层预览控制栏：全部 / 上一层 / 下一层 + 当前层文本
        // layerIndex = -1 表示显示全部层，其余索引只显示对应层。
        final int[] layerState = {-1};
        final Label layerLabel = new Label();
        layerLabel.setText(layerText(-1, layers));
        layerLabel.layout(layout -> layout.width(80).height(BAR_H).marginLeft(4));

        final Runnable refreshLayer = () -> {
            final int layer = layerState[0];
            layerLabel.setText(layerText(layer, layers));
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

        final Button allBtn = makeControlButton(Component.translatable("jei.thekerllos.source_ritual_array.all"), 32,
                event -> {
                    layerState[0] = -1;
                    refreshLayer.run();
                });
        final Button prevBtn = makeControlButton(Component.literal("-"), 22, event -> {
            layerState[0] = layerState[0] <= 0 ? layers - 1 : layerState[0] - 1;
            refreshLayer.run();
        });
        prevBtn.layout(layout -> layout.marginLeft(3));
        final Button nextBtn = makeControlButton(Component.literal("+"), 22, event -> {
            layerState[0] = layerState[0] < 0 || layerState[0] >= layers - 1
                    ? 0 : layerState[0] + 1;
            refreshLayer.run();
        });
        nextBtn.layout(layout -> layout.marginLeft(3));

        controlBar.addChild(allBtn);
        controlBar.addChild(prevBtn);
        controlBar.addChild(nextBtn);
        controlBar.addChild(layerLabel);
        root.addChild(controlBar);

        int rows = (ingredients.size() + 8) / 9;
        int columns = (ingredients.size() + rows - 1) / rows;
        for (int first = 0; first < ingredients.size(); first += columns) {
            int count = Math.min(columns, ingredients.size() - first);
            var row = new UIElement().layout(layout -> layout.width(WIDTH).height(SLOT_SIZE)
                    .marginTop(2).flexDirection(FlexDirection.ROW));
            for (int i = 0; i < count; i++) {
                var stack = ingredients.get(first + i);
                var io = stack.is(catalyst) ? IngredientIO.CATALYST : IngredientIO.INPUT;
                int left = i == 0 ? (WIDTH - count * SLOT_SIZE) / 2 : 0;
                var slot = new ItemSlot().setItem(stack).xeiRecipeIngredient(io);
                slot.layout(layout -> layout.width(SLOT_SIZE).height(SLOT_SIZE).marginLeft(left));
                slot.getStyle().backgroundTexture(slotBg);
                row.addChild(slot);
            }
            root.addChild(row);
        }

        return new ModularUI(UI.of(root));
    }

    private static Button makeControlButton(final Component label, final int width,
                                            final com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener action) {
        final Button button = new Button().setText(label).setOnClick(action);
        button.layout(layout -> layout.width(width).height(BAR_H));
        button.getStyle().backgroundTexture(BUTTON_BG);
        return button;
    }

    private static Component layerText(final int layer, int layers) {
        if (layer < 0) {
            return Component.translatable("jei.thekerllos.source_ritual_array.layer_all",
                    layers);
        }
        return Component.translatable("jei.thekerllos.source_ritual_array.layer_single",
                layer + 1, layers);
    }
}
