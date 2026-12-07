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
import dev.vfyjxf.taffy.style.FlexDirection;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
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

/**
 * 虚无仪式台 GUI 的 LDLib2 桥接：**唯一引用 LDLib2 类型的类**。
 * 方块与方块实体都无条件注册（标签/战利品表不会因条件注册而刷缺失引用错误），
 * 只有本类在实例装有 ldlib2 时才会被加载——{@link DemoCraftingBlock#use} 里先检查
 * {@code ModList.isLoaded("ldlib2")} 再调用 {@link #open}，未安装时 JVM 永不触碰本类。
 */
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

    /** 背景贴图：176×222 的完整界面（含槽位框与符文），1:1 贴。 */
    private static final IGuiTexture PANEL_TEXTURE = SpriteTexture
            .of(new ResourceLocation(TheKerllos.MODID, "textures/gui/demo_panel.png"))
            .setSprite(0, 0, PANEL_W, PANEL_H);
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

    /** 判断给定容器菜单是否属于虚无仪式台，供客户端渲染背景暗化时识别。 */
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
        if (!VoidRitualArrayMultiblock.isFormed(level, holder.pos)) {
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
                formedCache = VoidRitualArrayMultiblock.isFormed(level, centerPos);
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
        root.getStyle().backgroundTexture(PANEL_TEXTURE);

        int centerIndex = 0;
        int pedestalIndex = 0;
        final Level level = player.level();
        final BlockPos tablePos = demo.getBlockPos();
        for (int r = 0; r < SLOT_ROWS.length; r++) {
            final int rowIndex = r;
            final UIElement row = new UIElement().layout(layout -> {
                layout.width(PANEL_W).height(SLOT).flexDirection(FlexDirection.ROW);
                layout.marginTop(rowIndex == 0 ? GRID_Y : GRID_GAP_Y);
            });
            for (int c = 0; c < GRID_COLUMNS; c++) {
                final int left = c == 0 ? GRID_X : GRID_GAP_X;
                if (hasSlot(SLOT_ROWS[rowIndex], c)) {
                    final ItemSlot slot;
                    if (isCenterGrid(rowIndex, c)) {
                        // 中央 3×3 九宫格：正常可交互槽位（索引 0..8）。
                        slot = new ItemSlot().bind(demo.getItems(), centerIndex++);
                    } else {
                        // 外圈 8 个小方格：不可交互，仅实时显示对应虚无仪式基座中的物品。
                        final BlockPos offset = VoidRitualArrayMultiblock.PEDESTAL_OFFSETS[pedestalIndex++];
                        slot = new ItemSlot().bind(new PedestalDisplaySlot(level, tablePos.offset(offset)));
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

    private static boolean isCenterGrid(final int row, final int column) {
        return row >= 2 && row <= 4 && column >= 2 && column <= 4;
    }

    private static boolean hasSlot(final int[] columns, final int column) {
        for (final int candidate : columns) {
            if (candidate == column) {
                return true;
            }
        }
        return false;
    }

    /** 只读展示槽：完全禁止点击放取/拖拽/快捷移动，只实时镜像对应虚无仪式基座上存放的物品。 */
    private static final class PedestalDisplaySlot extends Slot {
        private final Level level;
        private final BlockPos pedestalPos;

        private PedestalDisplaySlot(final Level level, final BlockPos pedestalPos) {
            super(new SimpleContainer(1), 0, 0, 0);
            this.level = level;
            this.pedestalPos = pedestalPos.immutable();
        }

        @Override
        public ItemStack getItem() {
            if (level != null && level.isLoaded(pedestalPos)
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
