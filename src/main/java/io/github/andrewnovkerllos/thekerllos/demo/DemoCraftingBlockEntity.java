// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.inventory.InventorySlots;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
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
    private static final String ITEMS_TAG = "items";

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
        final UIElement root = new UIElement()
                .layout(layout -> layout.width(170).height(248).paddingAll(4).gapAll(2))
                .addClass("panel_bg");
        root.addChild(new Label().setText("演示合成台")
                .layout(layout -> layout.widthPercent(100)));
        int index = 0;
        for (final int[] columns : SLOT_ROWS) {
            final UIElement row = new UIElement().layout(layout -> layout.widthPercent(100)
                    .height(18)
                    .flexDirection(FlexDirection.ROW)
                    .justifyContent(AlignContent.CENTER)
                    .gapAll(2));
            int cursor = 0;
            for (final int column : columns) {
                for (int pad = cursor; pad < column; pad++) {
                    row.addChild(new UIElement().layout(layout -> layout.width(18).height(18)));
                }
                final ItemSlot slot = new ItemSlot().bind(items, index++);
                slot.layout(layout -> layout.width(18).height(18));
                row.addChild(slot);
                cursor = column + 1;
            }
            root.addChild(row);
        }
        root.addChild(new InventorySlots().layout(layout -> layout.marginTop(6)));
        return new ModularUI(UI.of(root), player);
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
