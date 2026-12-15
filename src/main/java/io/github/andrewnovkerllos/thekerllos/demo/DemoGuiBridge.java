// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.math.Position;
import dev.vfyjxf.taffy.style.FlexDirection;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** 两种仪式台共用的 LDLib2 菜单，槽位顺序由服务端与客户端共同构建。 */
public final class DemoGuiBridge implements BlockUIMenuType.BlockUI {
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
    private static final int[][] SOURCE_ROWS = {
            {1, 2, 3}, {0, 1, 2, 3, 4}, {0, 1, 2, 3, 4}, {0, 1, 2, 3, 4}, {1, 2, 3}
    };
    private static final int SLOT = 18;
    /** 面板与原版大箱子 GUI 同尺寸。 */
    private static final int PANEL_W = 176;
    private static final int PANEL_H = 222;
    private static final int GRID_COLUMNS = 7;
    private static final int GRID_X = 19;
    private static final int GRID_Y = 5;
    private static final int GRID_GAP_X = 2;
    private static final int GRID_GAP_Y = 1;
    private static final int INV_X = 7;
    private static final int INV_Y = 140;
    private static final int INV_ROWS = 3;
    private static final int INV_COLS = 9;
    private static final int HOTBAR_GAP = 4;

    private static final SpriteTexture VOID_PANEL = panel("demo_panel");
    private static final SpriteTexture SOURCE_PANEL = panel("source_ritual_panel");

    private static SpriteTexture panel(final String name) {
        return SpriteTexture.of(new ResourceLocation(TheKerllos.MODID, "textures/gui/" + name + ".png"))
                .setSprite(0, 0, PANEL_W, PANEL_H);
    }

    /** 11 列 × 9 行，最后 3 格空置。两套面板共用帧坐标。 */
    private static final Position[] FRAMES = createFrames();

    private static Position[] createFrames() {
        final Position[] frames = new Position[96];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = Position.ORIGIN.add(i % 11 * PANEL_W, i / 11 * PANEL_H);
        }
        return frames;
    }

    public static void updatePanelFrame(final long millis) {
        final Position position = FRAMES[(int) ((millis / 100L) % FRAMES.length)];
        VOID_PANEL.setSpritePosition(position);
        SOURCE_PANEL.setSpritePosition(position);
    }

    /** 槽位自身不再画底图，避免和背景里的槽框重复渲染。 */
    private static final IGuiTexture NO_SLOT_BG = new ColorRectTexture(0x00000000);

    private static final DemoGuiBridge INSTANCE = new DemoGuiBridge();

    private DemoGuiBridge() {
    }

    /** 在装有 ldlib2 时构造实现了 {@link BlockUIMenuType.BlockUI} 的仪式台方块，满足客户端菜单反序列化契约。 */
    public static Block createBlock(final BlockBehaviour.Properties properties) {
        return new Ldlib2DemoCraftingBlock(properties);
    }

    /** 直接调用 {@link BlockUIMenuType#openUI} 打开仪式台界面。 */
    public static void open(final ServerPlayer player, final BlockPos pos) {
        BlockUIMenuType.openUI(player, pos);
    }

    /** 判断给定容器菜单是否属于仪式台，供客户端渲染背景暗化时识别。 */
    public static boolean isRitualTableMenu(final AbstractContainerMenu menu) {
        return menu instanceof ModularUIContainerMenu modularMenu
                && modularMenu.uiHolder instanceof BoundBlockUIHolder;
    }

    @Override
    public BlockUIMenuType.BlockUIHolder createUIHolder(final Player player, final BlockPos pos,
                                                        final BlockState state) {
        return new BoundBlockUIHolder(this, player, pos, state,
                DemoCraftingBlockEntity.at(player.level(), pos));
    }

    /** 多方块成型状态复检间隔（tick），避免 stillValid 每刻遍历 118 格。 */
    private static final long FORMED_CHECK_INTERVAL_TICKS = 10L;

    @Override
    public boolean stillValid(final BlockUIMenuType.BlockUIHolder holder) {
        final Level level = holder.player.level();
        if (!level.isLoaded(holder.pos)
                || !holder.blockState.is(level.getBlockState(holder.pos).getBlock())) {
            return false;
        }
        if (holder.player.distanceToSqr(
                holder.pos.getX() + 0.5D, holder.pos.getY() + 0.5D, holder.pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        if (holder instanceof BoundBlockUIHolder bound) {
            if (bound.openedBe == null
                    || bound.openedBe.isRemoved()
                    || level != bound.openedLevel
                    || level.getBlockEntity(holder.pos) != bound.openedBe) {
                return false;
            }
            return bound.isFormedCached(level, holder.pos);
        }
        final boolean formed = holder.blockState.is(DemoRegistry.SOURCE_TABLE.get())
                ? SourceRitualArrayMultiblock.isFormed(level, holder.pos)
                : VoidRitualArrayMultiblock.isFormed(level, holder.pos);
        if (!formed) {
            return false;
        }
        return DemoCraftingBlockEntity.at(level, holder.pos) != null;
    }

    private static final class Ldlib2DemoCraftingBlock extends DemoCraftingBlock
            implements BlockUIMenuType.BlockUI {
        private Ldlib2DemoCraftingBlock(final BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public ModularUI createUI(final BlockUIMenuType.BlockUIHolder holder) {
            return INSTANCE.createUI(holder);
        }

        @Override
        public BlockUIMenuType.BlockUIHolder createUIHolder(final Player player, final BlockPos pos,
                                                            final BlockState state) {
            return new BoundBlockUIHolder(this, player, pos, state,
                    DemoCraftingBlockEntity.at(player.level(), pos));
        }

        @Override
        public boolean stillValid(final BlockUIMenuType.BlockUIHolder holder) {
            return INSTANCE.stillValid(holder);
        }
    }

    private static final class BoundBlockUIHolder extends BlockUIMenuType.BlockUIHolder {
        private final Level openedLevel;
        private final DemoCraftingBlockEntity openedBe;
        private long lastFormedCheckTick = Long.MIN_VALUE;
        private boolean formedCache = true;

        private BoundBlockUIHolder(final BlockUIMenuType.BlockUI blockUI, final Player player,
                                   final BlockPos pos, final BlockState blockState,
                                   final DemoCraftingBlockEntity openedBe) {
            super(blockUI, player, pos, blockState);
            this.openedLevel = player.level();
            this.openedBe = openedBe;
        }

        private boolean isFormedCached(final Level level, final BlockPos centerPos) {
            final long now = level.getGameTime();
            if (lastFormedCheckTick == Long.MIN_VALUE
                    || now < lastFormedCheckTick
                    || now - lastFormedCheckTick >= FORMED_CHECK_INTERVAL_TICKS) {
                formedCache = openedBe != null && openedBe.isSource()
                        ? SourceRitualArrayMultiblock.isFormed(level, centerPos)
                        : VoidRitualArrayMultiblock.isFormed(level, centerPos);
                lastFormedCheckTick = now;
            }
            return formedCache;
        }
    }

    @Override
    public ModularUI createUI(final BlockUIMenuType.BlockUIHolder holder) {
        final DemoCraftingBlockEntity demo =
                DemoCraftingBlockEntity.at(holder.player.level(), holder.pos);
        if (demo == null) {
            // Block removed while the GUI was open: empty panel; the holder's validity check
            // closes the menu shortly after.
            return new ModularUI(UI.of(new UIElement()
                    .layout(layout -> layout.width(PANEL_W).height(PANEL_H))), holder.player);
        }
        return buildUI(holder.player, demo);
    }

    /** 与服务端菜单共用同一份构建逻辑，保证两端槽位顺序一致。 */
    private ModularUI buildUI(final Player player, final DemoCraftingBlockEntity demo) {
        final UIElement root = new UIElement().layout(layout -> layout.width(PANEL_W).height(PANEL_H));
        final boolean source = demo.isSource();
        root.getStyle().backgroundTexture(source ? SOURCE_PANEL : VOID_PANEL);
        final int[][] rows = source ? SOURCE_ROWS : SLOT_ROWS;
        final int columns = source ? 5 : GRID_COLUMNS;
        final int gridX = source ? 39 : GRID_X;
        final int gridY = source ? 20 : GRID_Y;
        final int gapY = source ? 2 : GRID_GAP_Y;

        int itemIndex = 0;
        int pedestalIndex = 0;
        final Level level = player.level();
        final BlockPos tablePos = demo.getBlockPos();
        for (int r = 0; r < rows.length; r++) {
            final int rowIndex = r;
            final UIElement row = new UIElement().layout(layout -> {
                layout.width(PANEL_W).height(SLOT).flexDirection(FlexDirection.ROW);
                layout.marginTop(rowIndex == 0 ? gridY : gapY);
            });
            for (int c = 0; c < columns; c++) {
                final int left = c == 0 ? gridX : GRID_GAP_X;
                if (hasSlot(rows[rowIndex], c)) {
                    final ItemSlot slot;
                    final boolean inner = source ? isSourceCenterGrid(rowIndex, c) : isVoidCenterGrid(rowIndex, c);
                    if (inner) {
                        // 中央 3×3 九宫格：绑定仪式台自身可交互库存（槽位 0..8）。
                        slot = new ItemSlot().bind(demo.getItems(), itemIndex++);
                    } else {
                        // 外圈映射格（本源 12 格 / 虚无 8 格）：不可交互，仅实时显示对应仪式基座上的物品。
                        final BlockPos offset = source
                                ? SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS[pedestalIndex++]
                                : VoidRitualArrayMultiblock.PEDESTAL_OFFSETS[pedestalIndex++];
                        final Block expectedPedestal = source
                                ? TheKerllos.SOURCE_RITUAL_PEDESTAL.get()
                                : TheKerllos.VOID_RITUAL_PEDESTAL.get();
                        slot = new ItemSlot().bind(new PedestalDisplaySlot(level, tablePos.offset(offset), expectedPedestal));
                        slot.slotStyle(style -> style.acceptQuickMove(false)
                                .hoverOverlay(NO_SLOT_BG)
                                .showItemTooltips(true));
                    }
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

        final int gridHeight = gridY + rows.length * SLOT
                + (rows.length - 1) * gapY;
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

    private static boolean isVoidCenterGrid(final int row, final int column) {
        return row >= 2 && row <= 4 && column >= 2 && column <= 4;
    }

    private static boolean isSourceCenterGrid(final int row, final int column) {
        return row >= 1 && row <= 3 && column >= 1 && column <= 3;
    }

    private static boolean hasSlot(final int[] columns, final int column) {
        for (final int candidate : columns) {
            if (candidate == column) {
                return true;
            }
        }
        return false;
    }

    /** 只读展示槽：完全禁止点击放取/拖拽/快捷移动，只实时镜像对应仪式基座上存放的物品。 */
    private static final class PedestalDisplaySlot extends Slot {
        private final Level level;
        private final BlockPos pedestalPos;
        private final Block expectedPedestal;

        private PedestalDisplaySlot(final Level level, final BlockPos pedestalPos, final Block expectedPedestal) {
            super(new SimpleContainer(1), 0, 0, 0);
            this.level = level;
            this.pedestalPos = pedestalPos.immutable();
            this.expectedPedestal = expectedPedestal;
        }

        @Override
        public ItemStack getItem() {
            if (level != null && level.isLoaded(pedestalPos)
                    && level.getBlockState(pedestalPos).is(expectedPedestal)
                    && level.getBlockEntity(pedestalPos) instanceof VoidRitualPedestalBlockEntity pedestal) {
                return pedestal.getHeld().copy();
            }
            return ItemStack.EMPTY;
        }

        @Override
        public boolean hasItem() {
            return !getItem().isEmpty();
        }

        @Override
        public boolean mayPlace(final ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(final Player player) {
            return false;
        }

        @Override
        public boolean allowModification(final Player player) {
            return false;
        }

        @Override
        public void set(final ItemStack stack) {
            // 只读展示槽忽略任何写入。
        }

        @Override
        public void setByPlayer(final ItemStack stack) {
            // 只读展示槽忽略任何玩家写入。
        }

        @Override
        public ItemStack remove(final int amount) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setChanged() {
            // 只读展示槽不修改容器状态。
        }
    }
}
