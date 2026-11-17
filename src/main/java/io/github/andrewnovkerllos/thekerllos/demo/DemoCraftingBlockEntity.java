// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.MCSprites;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.FlexDirection;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 17 个槽位的演示方块实体：布局取自设计表 AC9:AK17 —— 中央 3×3 加外圈 8 个菱形位。
 * 只保留输入格，不留输出格；物品用普通 ItemStackHandler 存盘。
 */
public class DemoCraftingBlockEntity extends BlockEntity {
    /** 7×7 网格里每一行有槽的列号（0..6），其余位置留空。 */
    private static final int[][] SLOT_ROWS = {
            {3},
            {1, 5},
            {2, 3, 4},
            {0, 2, 3, 4, 6},
            {2, 3, 4},
            {1, 5},
            {3}
    };
    private static final int SLOT_COUNT = 17;
    /** 设计表里这块格子的列数（7×7，四周各留 1 格是表里的范围边距）。 */
    private static final int GRID_COLUMNS = 7;
    private static final String ITEMS_TAG = "items";
    /** 原版箱子 GUI 同款 3px 外框，整张 170×248 图 1:1 绘制（面板尺寸固定，不做九宫格拉伸）。 */
    private static final IGuiTexture PANEL_TEXTURE = SpriteTexture
            .of(new ResourceLocation(TheKerllos.MODID, "textures/gui/demo_panel.png"))
            .setSprite(0, 0, 170, 248);

    private final ItemStackHandler items = new ItemStackHandler(SLOT_COUNT) {
        @Override
        protected void onContentsChanged(final int slot) {
            setChanged();
        }
    };
    private final LazyOptional<IItemHandler> itemsCapability = LazyOptional.of(() -> items);

    public DemoCraftingBlockEntity(final BlockPos pos, final BlockState state) {
        super(DemoRegistry.DEMO_BLOCK_ENTITY.get(), pos, state);
    }

    /** 与服务端菜单共用同一份构建逻辑，保证两端槽位顺序一致。 */
    public ModularUI createUI(final Player player) {
        // 170×248：左右各 4px 边距后内容宽 162，刚好等于玩家背包 9×18；
        // 竖直方向 = 标题 9 + 8 个 1px 间距 + 7 行格子 132 + 背包 77 + 间隔 4 + 上下边距 8 = 238，留 10px 余量。
        final UIElement root = new UIElement()
                .layout(layout -> layout.width(170).height(248).paddingAll(4).gapAll(1));
        // 原版箱子 GUI 同款 3px 外框；贴图 assets/thekerllos/textures/gui/demo_panel.png 可直接改。
        root.getStyle().backgroundTexture(PANEL_TEXTURE);
        final Label title = new Label();
        title.setText("演示合成台");
        title.textStyle(style -> style.textColor(0xFF404040).textShadow(false));
        title.layout(layout -> layout.widthPercent(100).height(9));
        root.addChild(title);
        int index = 0;
        for (final int[] columns : SLOT_ROWS) {
            final UIElement row = new UIElement().layout(layout -> layout.widthPercent(100)
                    .height(18)
                    .flexDirection(FlexDirection.ROW)
                    .justifyContent(AlignContent.CENTER)
                    .gapAll(2));
            // 每行都补满 7 列（含尾部空位），这样行宽一致、菱形在竖直方向对齐。
            for (int column = 0; column < GRID_COLUMNS; column++) {
                if (hasSlot(columns, column)) {
                    final ItemSlot slot = new ItemSlot().bind(items, index++);
                    slot.getStyle().backgroundTexture(MCSprites.RECT_1);
                    slot.layout(layout -> layout.width(18).height(18));
                    row.addChild(slot);
                } else {
                    row.addChild(new UIElement().layout(layout -> layout.width(18).height(18)));
                }
            }
            root.addChild(row);
        }
        final InventorySlots inventory = new InventorySlots();
        inventory.apply(slot -> slot.getStyle().backgroundTexture(MCSprites.RECT_1));
        inventory.layout(layout -> layout.width(162).marginTop(4));
        root.addChild(inventory);
        return new ModularUI(UI.of(root, StylesheetManager.MC), player);
    }

    private static boolean hasSlot(final int[] columns, final int column) {
        for (final int candidate : columns) {
            if (candidate == column) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(ITEMS_TAG, items.serializeNBT());
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        items.deserializeNBT(tag.getCompound(ITEMS_TAG));
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull final Capability<T> capability,
                                             @Nullable final Direction side) {
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            return itemsCapability.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemsCapability.invalidate();
    }
}
