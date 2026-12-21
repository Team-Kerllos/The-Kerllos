// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.sync.SyncValue;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.SyncStrategy;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.TaffyPosition;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ReforgingTableBlock.TableEntity;
import io.github.andrewnovkerllos.thekerllos.block.ReforgingTableBlock.Variant;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.Map;

/**
 * 四款重铸台共用的 LDLib2 GUI 桥接类（176×228 面板，第三版定稿布局）。
 *
 * <p>布局坐标（1:1 像素对齐 v3 贴图）：</p>
 * <ul>
 *     <li>左上角标题：(8, 6)，原版字号、无阴影、#3F2210</li>
 *     <li>左魔力槽内腔：(17, 25)，10×80；右魔力槽内腔：(149, 25)，10×80</li>
 *     <li>4×4 方形按钮：(45 + c*22, 22 + r*22)，20×20，可点击切换并同步/持久化</li>
 *     <li>下方 3 格分离物品槽：(42, 120) / (79, 120) / (116, 120)，18×18</li>
 *     <li>玩家背包 3×9：(7, 147)；快捷栏 1×9：(7, 205)</li>
 * </ul>
 */
public final class ReforgingTableGuiBridge implements BlockUIMenuType.BlockUI {
    private static final int PANEL_W = 176;
    private static final int PANEL_H = 228;
    private static final int TITLE_X = 8;
    private static final int TITLE_Y = 6;
    private static final int TITLE_COLOR = 0xFF3F2210;

    private static final int GRID_X0 = 45;
    private static final int GRID_Y0 = 22;
    private static final int GRID_STEP = 22;
    private static final int BTN_SIZE = 20;

    private static final int LEFT_BAR_X = 17;
    private static final int RIGHT_BAR_X = 149;
    private static final int BAR_Y = 25;
    private static final int BAR_W = 10;
    private static final int BAR_H = 80;
    private static final int BAR_CAP_H = 2;

    private static final int[] OUTPUT_SLOT_X = {42, 79, 116};
    private static final int OUTPUT_SLOT_Y = 120;
    private static final int SLOT_SIZE = 18;
    private static final int INV_X = 7;
    private static final int INV_Y = 147;
    private static final int HOTBAR_Y = 205;

    private static final String TEX_PREFIX = "textures/gui/reforging_table/";
    private static final IGuiTexture TRANSPARENT = new ColorRectTexture(0x00000000);

    private static final Map<Variant, SpriteTexture> PANELS = createPanels();
    private static final SpriteTexture BTN_UP = sprite("btn_up", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture BTN_HOVER = sprite("btn_hover", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture BTN_PRESSED = sprite("btn_pressed", BTN_SIZE, BTN_SIZE);

    private static final ReforgingTableGuiBridge INSTANCE = new ReforgingTableGuiBridge();

    private ReforgingTableGuiBridge() {
    }

    private static Map<Variant, SpriteTexture> createPanels() {
        final EnumMap<Variant, SpriteTexture> map = new EnumMap<>(Variant.class);
        for (Variant variant : Variant.values()) {
            map.put(variant, sprite("panel_" + variant.key, PANEL_W, PANEL_H));
        }
        return map;
    }

    private static SpriteTexture sprite(String name, int width, int height) {
        return SpriteTexture.of(new ResourceLocation(TheKerllos.MODID, TEX_PREFIX + name + ".png"))
                .setSprite(0, 0, width, height);
    }

    public static Block createBlock(BlockBehaviour.Properties properties) {
        return new Ldlib2ReforgingTableBlock(properties);
    }

    public static void open(ServerPlayer player, BlockPos pos) {
        BlockUIMenuType.openUI(player, pos);
    }

    public static boolean isReforgingTableMenu(AbstractContainerMenu menu) {
        return menu instanceof ModularUIContainerMenu modularMenu
                && modularMenu.uiHolder instanceof BoundUIHolder;
    }

    @Override
    public BlockUIMenuType.BlockUIHolder createUIHolder(Player player, BlockPos pos, BlockState state) {
        return new BoundUIHolder(this, player, pos, state, TableEntity.at(player.level(), pos));
    }

    @Override
    public boolean stillValid(BlockUIMenuType.BlockUIHolder holder) {
        final Level level = holder.player.level();
        if (!level.isLoaded(holder.pos)
                || !holder.blockState.is(level.getBlockState(holder.pos).getBlock())) {
            return false;
        }
        if (holder.player.distanceToSqr(
                holder.pos.getX() + 0.5D, holder.pos.getY() + 0.5D, holder.pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        if (holder instanceof BoundUIHolder bound) {
            return bound.openedBe != null
                    && !bound.openedBe.isRemoved()
                    && level == bound.openedLevel
                    && level.getBlockEntity(holder.pos) == bound.openedBe;
        }
        return TableEntity.at(level, holder.pos) != null;
    }

    @Override
    public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
        final TableEntity table = TableEntity.at(holder.player.level(), holder.pos);
        if (table == null) {
            return new ModularUI(UI.of(new UIElement()
                    .layout(layout -> layout.width(PANEL_W).height(PANEL_H))), holder.player);
        }
        return buildUI(holder.player, table);
    }

    private ModularUI buildUI(Player player, TableEntity table) {
        final Variant variant = table.variant();
        final boolean isRemote = player.level().isClientSide;
        final UIElement root = new UIElement().layout(layout -> layout.width(PANEL_W).height(PANEL_H));
        root.getStyle().backgroundTexture(PANELS.get(variant));

        // 标题：原版容器字号，由客户端本地化字体实时绘制，不烘焙进底图 PNG。
        final Label title = new Label();
        title.setText(Component.translatable(variant.titleTranslationKey()));
        title.textStyle(style -> style
                .textColor(TITLE_COLOR)
                .textShadow(false)
                .adaptiveWidth(true)
                .adaptiveHeight(true)
                .textAlignHorizontal(Horizontal.LEFT)
                .textAlignVertical(Vertical.TOP));
        title.layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(TITLE_X)
                .top(TITLE_Y));
        root.addChild(title);

        // 左右两道无刻度魔力读条槽。
        final ManaBarView leftBar = createManaBar(root, LEFT_BAR_X, variant.leftBarKey, variant.leftAttribute);
        final ManaBarView rightBar = createManaBar(root, RIGHT_BAR_X, variant.rightBarKey, variant.rightAttribute);

        // 中央 4×4 可按方形按钮（目前留空图案层，支持独立切换、音效、同步与 NBT 持久化）。
        final Button[] buttons = new Button[TableEntity.BUTTON_COUNT];
        for (int i = 0; i < TableEntity.BUTTON_COUNT; i++) {
            final int index = i;
            final int row = i / 4;
            final int col = i % 4;
            final Button btn = new Button();
            btn.noText();
            btn.layout(layout -> layout
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(GRID_X0 + col * GRID_STEP)
                    .top(GRID_Y0 + row * GRID_STEP)
                    .width(BTN_SIZE)
                    .height(BTN_SIZE));
            btn.setOnServerClick(event -> {
                if (table.isRemoved() || !(player instanceof ServerPlayer serverPlayer)) {
                    return;
                }
                final BlockPos pos = table.getBlockPos();
                if (serverPlayer.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
                    return;
                }
                table.toggleButton(index);
            });
            applyButtonVisual(btn, table.isButtonPressed(index));
            buttons[i] = btn;
            root.addChild(btn);
        }

        // 下方 3 格分离物品槽（绑定方块实体 3 槽库存）。
        for (int i = 0; i < TableEntity.SLOT_COUNT; i++) {
            final int x = OUTPUT_SLOT_X[i];
            final ItemSlot slot = new ItemSlot().bind(table.getItems(), i);
            slot.layout(layout -> layout
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(x)
                    .top(OUTPUT_SLOT_Y)
                    .width(SLOT_SIZE)
                    .height(SLOT_SIZE));
            slot.getStyle().backgroundTexture(TRANSPARENT);
            root.addChild(slot);
        }

        // 玩家主背包 3×9。
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addPlayerSlot(root, player, 9 + r * 9 + c, INV_X + c * SLOT_SIZE, INV_Y + r * SLOT_SIZE);
            }
        }
        // 玩家快捷栏 1×9。
        for (int c = 0; c < 9; c++) {
            addPlayerSlot(root, player, c, INV_X + c * SLOT_SIZE, HOTBAR_Y);
        }

        // 初始化首帧读条状态，并挂载服务端→客户端增量同步值。
        final int[] barState = {table.getLeftMana(), table.getRightMana(), table.getManaCapacity()};
        leftBar.update(barState[0], barState[2]);
        rightBar.update(barState[1], barState[2]);

        // 每个查看者独立同步，解锁时即使魔力量不变也要刷新提示。
        if (variant.leftAttribute == ManaAttribute.MANA4) {
            root.addSyncValue(createIntSync("fourth_known", isRemote, 0,
                    () -> FourthState.isKnown(player) ? 1 : 0, value -> {
                        leftBar.fourthKnown = value == 1;
                        leftBar.update(barState[0], barState[2]);
                    }));
        }
        root.addSyncValue(createIntSync("button_mask", isRemote, table.getButtonMask(), table::getButtonMask,
                mask -> {
                    for (int i = 0; i < buttons.length; i++) {
                        applyButtonVisual(buttons[i], (mask & (1 << i)) != 0);
                    }
                }));
        root.addSyncValue(createIntSync("left_mana", isRemote, barState[0], table::getLeftMana, value -> {
            barState[0] = value;
            leftBar.update(barState[0], barState[2]);
        }));
        root.addSyncValue(createIntSync("right_mana", isRemote, barState[1], table::getRightMana, value -> {
            barState[1] = value;
            rightBar.update(barState[1], barState[2]);
        }));
        root.addSyncValue(createIntSync("mana_capacity", isRemote, barState[2], table::getManaCapacity, cap -> {
            barState[2] = Math.max(1, cap);
            leftBar.update(barState[0], barState[2]);
            rightBar.update(barState[1], barState[2]);
        }));

        // 不套 mc 样式表：底图与按钮纹理均已按 1:1 像素绘制。
        return new ModularUI(UI.of(root), player);
    }

    private static void addPlayerSlot(UIElement root, Player player, int slotIndex, int x, int y) {
        final ItemSlot slot = new ItemSlot().bind(new Slot(player.getInventory(), slotIndex, 0, 0));
        slot.layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(x)
                .top(y)
                .width(SLOT_SIZE)
                .height(SLOT_SIZE));
        slot.getStyle().backgroundTexture(TRANSPARENT);
        root.addChild(slot);
    }

    private static void applyButtonVisual(Button button, boolean pressed) {
        final IGuiTexture base = pressed ? BTN_PRESSED : BTN_UP;
        final IGuiTexture hover = pressed ? BTN_PRESSED : BTN_HOVER;
        button.buttonStyle(style -> style
                .baseTexture(base)
                .hoverTexture(hover)
                .pressedTexture(BTN_PRESSED));
    }

    private static SyncValue<Integer> createIntSync(String name, boolean isRemote, int initial,
                                                    java.util.function.Supplier<Integer> serverGetter,
                                                    java.util.function.Consumer<Integer> clientListener) {
        final SyncValue<Integer> sync = new SyncValue<>(name, Integer.class, initial);
        sync.setAcceptSync(isRemote);
        sync.setToSync(!isRemote);
        sync.setSyncStrategy(SyncStrategy.CHANGED_PERIODIC);
        if (!isRemote) {
            sync.setValueProvider(serverGetter);
        } else {
            sync.addListener(value -> clientListener.accept(value == null ? 0 : value));
        }
        return sync;
    }

    private static ManaBarView createManaBar(UIElement root, int x,
                                             String barKey, ManaAttribute attribute) {
        final UIElement container = new UIElement().layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(x)
                .top(BAR_Y)
                .width(BAR_W)
                .height(BAR_H));
        container.getStyle().backgroundTexture(TRANSPARENT);

        final SpriteTexture bodyTex = sprite("bar_" + barKey, BAR_W, BAR_H);
        final SpriteTexture capTex = sprite("bar_" + barKey + "_top", BAR_W, BAR_CAP_H);

        final UIElement fill = new UIElement().layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(BAR_H)
                .width(BAR_W)
                .height(0));
        fill.getStyle().backgroundTexture(bodyTex);

        final UIElement cap = new UIElement().layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(0)
                .width(BAR_W)
                .height(BAR_CAP_H));
        cap.getStyle().backgroundTexture(capTex);

        fill.addChild(cap);
        fill.setVisible(false);
        container.addChild(fill);
        root.addChild(container);
        return new ManaBarView(attribute, container, fill, bodyTex, cap);
    }

    private static final class ManaBarView {
        private boolean fourthKnown;
        private final ManaAttribute attribute;
        private final UIElement container;
        private final UIElement fill;
        private final SpriteTexture bodyTex;
        private final UIElement cap;

        private ManaBarView(ManaAttribute attribute, UIElement container,
                            UIElement fill, SpriteTexture bodyTex, UIElement cap) {
            this.attribute = attribute;
            this.container = container;
            this.fill = fill;
            this.bodyTex = bodyTex;
            this.cap = cap;
        }

        private void update(int current, int capacity) {
            final int safeCap = Math.max(1, capacity);
            final int safeCur = Math.max(0, Math.min(current, safeCap));
            if (safeCur <= 0) {
                fill.setVisible(false);
            } else {
                final int fillH = Math.max(2, Math.round(BAR_H * (safeCur / (float) safeCap)));
                final int topY = BAR_H - fillH;
                bodyTex.setSprite(0, topY, BAR_W, fillH);
                fill.layout(layout -> layout.top(topY).height(fillH));
                cap.setVisible(fillH >= BAR_CAP_H);
                fill.setVisible(true);
            }
            container.getStyle().tooltips(buildTooltip(safeCur, safeCap));
        }

        private Component buildTooltip(int current, int capacity) {
            if (attribute == ManaAttribute.MANA4 && !fourthKnown) {
                return Component.literal("???")
                        .withStyle(ChatFormatting.OBFUSCATED, ChatFormatting.WHITE)
                        .append(Component.literal(": " + current + " / " + capacity)
                                .withStyle(style -> style.withObfuscated(false).withColor(ChatFormatting.GRAY)));
            }
            // 虚无原色 #000080 在深色 tooltip 底上过暗，提亮至 #5E6FC9。
            final int rgb = attribute == ManaAttribute.MANA2 ? 0x5E6FC9 : ManaTooltipText.colorOf(attribute.ordinal());
            final MutableComponent line = Component.literal(attribute.displayName())
                    .withStyle(style -> style.withColor(TextColor.fromRgb(rgb)));
            return line.append(Component.literal(": " + current + " / " + capacity)
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class Ldlib2ReforgingTableBlock extends ReforgingTableBlock
            implements BlockUIMenuType.BlockUI {
        private Ldlib2ReforgingTableBlock(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public ModularUI createUI(BlockUIMenuType.BlockUIHolder holder) {
            return INSTANCE.createUI(holder);
        }

        @Override
        public BlockUIMenuType.BlockUIHolder createUIHolder(Player player, BlockPos pos, BlockState state) {
            return INSTANCE.createUIHolder(player, pos, state);
        }

        @Override
        public boolean stillValid(BlockUIMenuType.BlockUIHolder holder) {
            return INSTANCE.stillValid(holder);
        }
    }

    private static final class BoundUIHolder extends BlockUIMenuType.BlockUIHolder {
        private final Level openedLevel;
        private final TableEntity openedBe;

        private BoundUIHolder(BlockUIMenuType.BlockUI blockUI, Player player, BlockPos pos,
                              BlockState blockState, TableEntity openedBe) {
            super(blockUI, player, pos, blockState);
            this.openedLevel = player.level();
            this.openedBe = openedBe;
        }
    }
}
