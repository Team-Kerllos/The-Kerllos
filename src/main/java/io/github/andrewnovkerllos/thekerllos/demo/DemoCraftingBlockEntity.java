// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import dev.vfyjxf.taffy.style.FlexDirection;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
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
 * 背景是一张 176×222 的整图（槽位框、符文都已画进贴图），代码只按坐标摆透明槽位，避免重复渲染。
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
    private static final int GRID_COLUMNS = 7;
    private static final int SLOT = 18;
    /** 面板与原版大箱子 GUI 同尺寸。 */
    private static final int PANEL_W = 176;
    private static final int PANEL_H = 222;
    private static final int GRID_X = 19;
    private static final int GRID_Y = 5;
    private static final int GRID_GAP_X = 2;
    private static final int GRID_GAP_Y = 1;
    private static final int INV_X = 7;
    private static final int INV_Y = 140;
    private static final int INV_ROWS = 3;
    private static final int INV_COLS = 9;
    private static final int HOTBAR_GAP = 4;
    private static final String ITEMS_TAG = "items";

    /** 背景贴图：176×222 的完整界面（含槽位框与符文），1:1 贴。 */
    private static final IGuiTexture PANEL_TEXTURE = SpriteTexture
            .of(new ResourceLocation(TheKerllos.MODID, "textures/gui/demo_panel.png"))
            .setSprite(0, 0, PANEL_W, PANEL_H);
    /** 槽位自身不再画底图，避免和背景里的槽框重复渲染。 */
    private static final IGuiTexture NO_SLOT_BG = new ColorRectTexture(0x00000000);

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
        final UIElement root = new UIElement().layout(layout -> layout.width(PANEL_W).height(PANEL_H));
        root.getStyle().backgroundTexture(PANEL_TEXTURE);

        int index = 0;
        for (int r = 0; r < SLOT_ROWS.length; r++) {
            final int rowIndex = r;
            final UIElement row = new UIElement().layout(layout -> {
                layout.width(PANEL_W).height(SLOT).flexDirection(FlexDirection.ROW);
                layout.marginTop(rowIndex == 0 ? GRID_Y : GRID_GAP_Y);
            });
            for (int c = 0; c < GRID_COLUMNS; c++) {
                final int left = c == 0 ? GRID_X : GRID_GAP_X;
                if (hasSlot(SLOT_ROWS[rowIndex], c)) {
                    final ItemSlot slot = new ItemSlot().bind(items, index++);
                    slot.layout(layout -> layout.width(SLOT).height(SLOT).marginLeft(left));
                    slot.getStyle().backgroundTexture(NO_SLOT_BG);
                    row.addChild(slot);
                } else {
                    row.addChild(new UIElement()
                            .layout(layout -> layout.width(SLOT).height(SLOT).marginLeft(left)));
                }
            }
            root.addChild(row);
        }

        final int gridHeight = GRID_Y + SLOT_ROWS.length * SLOT
                + (SLOT_ROWS.length - 1) * GRID_GAP_Y;
        final UIElement inventory = new UIElement().layout(layout -> layout.width(PANEL_W)
                .height(INV_ROWS * SLOT + HOTBAR_GAP + SLOT)
                .marginTop(INV_Y - gridHeight));
        for (int r = 0; r < INV_ROWS; r++) {
            inventory.addChild(playerRow(player, 9 + r * INV_COLS));
        }
        final UIElement hotbar = playerRow(player, 0);
        hotbar.layout(layout -> layout.marginTop(HOTBAR_GAP));
        inventory.addChild(hotbar);
        root.addChild(inventory);

        // 不套 mc 样式表：槽底图已画进背景，样式表再给 item-slot 上底图会重复渲染。
        return new ModularUI(UI.of(root), player);
    }

    private UIElement playerRow(final Player player, final int startIndex) {
        final UIElement row = new UIElement().layout(layout -> layout.width(INV_COLS * SLOT)
                .height(SLOT)
                .flexDirection(FlexDirection.ROW)
                .marginLeft(INV_X));
        for (int i = 0; i < INV_COLS; i++) {
            final ItemSlot slot = new ItemSlot().bind(new Slot(player.getInventory(), startIndex + i, 0, 0));
            slot.layout(layout -> layout.width(SLOT).height(SLOT));
            slot.getStyle().backgroundTexture(NO_SLOT_BG);
            row.addChild(slot);
        }
        return row;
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
