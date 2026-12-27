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
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.Variant;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingData;
import io.github.andrewnovkerllos.thekerllos.etching.InscriptionRanks;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingInscription;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingRegistry;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 三相与四相蚀刻台共用的 LDLib2 GUI 桥接类（176×228 面板，双无色魔力槽 + M1 连通选路与刷新/确认）。
 *
 * <p>布局坐标（1:1 像素对齐贴图）：</p>
 * <ul>
 *     <li>左上角标题：(8, 6)，原版字号、无阴影、#3F2210</li>
 *     <li>左无色魔力槽：(17, 25)，10×80；右无色魔力槽：(149, 25)，10×80</li>
 *     <li>4×4 方形按钮：(45 + c*22, 22 + r*22)，20×20，2px 间隙绘制相邻连线</li>
 *     <li>左下刷新按钮：(13, 120)，20×18；右下确认蚀刻按钮：(143, 120)，20×18</li>
 *     <li>下方 3 格分离物品槽：(42, 120) 左供能/代价 / (79, 120) 中蚀刻对象 / (116, 120) 右辅料</li>
 *     <li>玩家背包 3×9：(7, 147)；快捷栏 1×9：(7, 205)</li>
 * </ul>
 */
public final class EtchingTableGuiBridge implements BlockUIMenuType.BlockUI {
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
    private static final int BAR_ANIM_FRAMES = 12;
    private static final long BAR_FRAME_MS = 100L;

    private static final int REFRESH_BTN_X = 13;
    private static final int CONFIRM_BTN_X = 143;
    private static final int ACTION_BTN_Y = 120;
    private static final int ACTION_BTN_W = 20;
    private static final int ACTION_BTN_H = 18;

    private static final int[] OUTPUT_SLOT_X = {42, 79, 116};
    private static final int OUTPUT_SLOT_Y = 120;
    private static final int SLOT_SIZE = 18;
    private static final int INV_X = 7;
    private static final int INV_Y = 147;
    private static final int HOTBAR_Y = 205;

    private static final String TEX_PREFIX = "textures/gui/etching_table/";
    private static final IGuiTexture TRANSPARENT = new ColorRectTexture(0x00000000);
    private static final IGuiTexture LINK_GLOW = new ColorRectTexture(0xFFFFDF89);

    private static final Map<Variant, SpriteTexture> PANELS = createPanels();
    private static final SpriteTexture BTN_UP = sprite("btn_up", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture BTN_HOVER = sprite("btn_hover", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture BTN_PRESSED = sprite("btn_pressed", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture ICON_POSITIVE = sprite("icon_positive", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture ICON_NEGATIVE = sprite("icon_negative", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture ICON_TRADEOFF = sprite("icon_tradeoff", BTN_SIZE, BTN_SIZE);
    private static final SpriteTexture REFRESH_UP = sprite("btn_refresh_up", ACTION_BTN_W, ACTION_BTN_H);
    private static final SpriteTexture REFRESH_HOVER = sprite("btn_refresh_hover", ACTION_BTN_W, ACTION_BTN_H);
    private static final SpriteTexture REFRESH_DISABLED = sprite("btn_refresh_disabled", ACTION_BTN_W, ACTION_BTN_H);
    private static final SpriteTexture CONFIRM_UP = sprite("btn_confirm_up", ACTION_BTN_W, ACTION_BTN_H);
    private static final SpriteTexture CONFIRM_HOVER = sprite("btn_confirm_hover", ACTION_BTN_W, ACTION_BTN_H);
    private static final SpriteTexture CONFIRM_DISABLED = sprite("btn_confirm_disabled", ACTION_BTN_W, ACTION_BTN_H);

    private static final EtchingTableGuiBridge INSTANCE = new EtchingTableGuiBridge();

    private EtchingTableGuiBridge() {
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
        return new Ldlib2EtchingTableBlock(properties);
    }

    public static void open(ServerPlayer player, BlockPos pos) {
        BlockUIMenuType.openUI(player, pos);
    }

    public static boolean isEtchingTableMenu(AbstractContainerMenu menu) {
        return menu instanceof ModularUIContainerMenu modularMenu
                && modularMenu.uiHolder instanceof BoundUIHolder;
    }

    /** 由客户端渲染钩子调用，仅驱动当前打开界面的双魔力槽 12 帧竖向流沙动画（无跨线程共享状态）。 */
    public static void updateBarFrame(final AbstractContainerMenu menu, final long millis) {
        if (!(menu instanceof ModularUIContainerMenu modularMenu)
                || !(modularMenu.uiHolder instanceof BoundUIHolder bound)) {
            return;
        }
        final int frame = (int) (Math.floorMod(millis, BAR_FRAME_MS * BAR_ANIM_FRAMES) / BAR_FRAME_MS);
        bound.updateBars(frame);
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
        return buildUI(holder.player, table, holder instanceof BoundUIHolder bound ? bound : null);
    }

    private ModularUI buildUI(Player player, TableEntity table, @Nullable BoundUIHolder boundHolder) {
        final Variant variant = table.variant();
        final boolean isRemote = player.level().isClientSide;
        final TableEntity.Draft draft = table.new Draft();
        if (!isRemote && EtchingData.ensureBoard(table.getTargetStack(), player.level().random)) {
            table.setChanged();
        }

        final UIElement root = new UIElement().layout(layout -> layout.width(PANEL_W).height(PANEL_H));
        root.getStyle().backgroundTexture(PANELS.get(variant));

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

        final ManaBarView leftBar = createManaBar(root, LEFT_BAR_X);
        final ManaBarView rightBar = createManaBar(root, RIGHT_BAR_X);
        if (isRemote && boundHolder != null) {
            boundHolder.attachClientBars(leftBar, rightBar);
        }

        // 24 条 2px 间隙连接纹路（12 横 + 12 纵），相邻两格均选中时点亮。
        final List<LinkView> links = new ArrayList<>(24);
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 3; c++) {
                final int a = r * 4 + c;
                final int b = a + 1;
                final int lx = GRID_X0 + c * GRID_STEP + BTN_SIZE;
                final int ly = GRID_Y0 + r * GRID_STEP + 6;
                final UIElement seg = new UIElement().layout(layout -> layout
                        .positionType(TaffyPosition.ABSOLUTE)
                        .left(lx)
                        .top(ly)
                        .width(GRID_STEP - BTN_SIZE)
                        .height(8));
                seg.getStyle().backgroundTexture(LINK_GLOW);
                seg.setVisible(false);
                root.addChild(seg);
                links.add(new LinkView(a, b, seg));
            }
        }
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 4; c++) {
                final int a = r * 4 + c;
                final int b = a + 4;
                final int lx = GRID_X0 + c * GRID_STEP + 6;
                final int ly = GRID_Y0 + r * GRID_STEP + BTN_SIZE;
                final UIElement seg = new UIElement().layout(layout -> layout
                        .positionType(TaffyPosition.ABSOLUTE)
                        .left(lx)
                        .top(ly)
                        .width(8)
                        .height(GRID_STEP - BTN_SIZE));
                seg.getStyle().backgroundTexture(LINK_GLOW);
                seg.setVisible(false);
                root.addChild(seg);
                links.add(new LinkView(a, b, seg));
            }
        }

        // 中央 4×4 按钮区：显示极性图标（金+、银-、淡蓝%），按四邻域连通规则选路。
        final Button[] buttons = new Button[TableEntity.BUTTON_COUNT];
        final UIElement[] iconOverlays = new UIElement[TableEntity.BUTTON_COUNT];
        final Label[] badges = new Label[TableEntity.BUTTON_COUNT];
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
            final UIElement icon = new UIElement().layout(layout -> layout
                    .positionType(TaffyPosition.ABSOLUTE)
                    .left(0)
                    .top(0)
                    .width(BTN_SIZE)
                    .height(BTN_SIZE));
            icon.getStyle().backgroundTexture(TRANSPARENT);
            icon.setVisible(false);
            btn.addChild(icon);
            Label badge = new Label();
            badge.textStyle(style -> style.fontSize(6F).textShadow(true)
                    .adaptiveWidth(true).adaptiveHeight(true));
            badge.layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).left(12).top(1));
            badge.setVisible(false);
            btn.addChild(badge);
            badges[i] = badge;
            btn.setOnServerClick(event -> {
                if (table.isRemoved() || !(player instanceof ServerPlayer serverPlayer)) {
                    return;
                }
                if (!withinReach(serverPlayer, table.getBlockPos())
                    || (FourthState.isFourthStateItem(table.getTargetStack()) && !FourthState.isKnown(serverPlayer))) {
                    return;
                }
                draft.toggle(index);
            });
            buttons[i] = btn;
            iconOverlays[i] = icon;
            root.addChild(btn);
        }

        // 左下刷新按钮（刷新 4×4 待选刻印）。
        final Button refreshBtn = new Button();
        refreshBtn.noText();
        refreshBtn.layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(REFRESH_BTN_X)
                .top(ACTION_BTN_Y)
                .width(ACTION_BTN_W)
                .height(ACTION_BTN_H));
        refreshBtn.setOnServerClick(event -> {
            if (table.isRemoved() || !(player instanceof ServerPlayer serverPlayer)) {
                return;
            }
            if (!withinReach(serverPlayer, table.getBlockPos())
                    || (FourthState.isFourthStateItem(table.getTargetStack()) && !FourthState.isKnown(serverPlayer))) {
                return;
            }
            draft.refresh(serverPlayer);
        });
        root.addChild(refreshBtn);

        // 右下确认蚀刻按钮（确认写入相连刻印，选少更贵）。
        final Button confirmBtn = new Button();
        confirmBtn.noText();
        confirmBtn.layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(CONFIRM_BTN_X)
                .top(ACTION_BTN_Y)
                .width(ACTION_BTN_W)
                .height(ACTION_BTN_H));
        confirmBtn.setOnServerClick(event -> {
            if (table.isRemoved() || !(player instanceof ServerPlayer serverPlayer)) {
                return;
            }
            if (!withinReach(serverPlayer, table.getBlockPos())
                    || (FourthState.isFourthStateItem(table.getTargetStack()) && !FourthState.isKnown(serverPlayer))) {
                return;
            }
            draft.confirm(serverPlayer);
        });
        root.addChild(confirmBtn);

        // 下方 3 格分离物品槽（左：能源/代价；中：蚀刻对象；右：辅料）。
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

        // 客户端视图状态容器（驱动全部按钮文案、连线、动态属性流沙魔力槽与预览 tooltip）。
        final int[] barState = {
                table.getLeftMana(),
                table.getRightMana(),
                table.getManaCapacity(),
                manaTypeCode(table.getStoredAttribute(), player),
                (!isRemote && FourthState.isKnown(player)) ? 1 : 0
        };
        final int[] maskHolder = {0};
        final EtchingData.ClientSnapshot[] snapHolder = {
                EtchingData.ClientSnapshot.decode(encodeTableSnapshot(table, player))
        };

        final Runnable refreshView = () -> updateAllViews(
                leftBar, rightBar, buttons, iconOverlays, badges, links, refreshBtn, confirmBtn,
                barState[0], barState[1], barState[2],
                decodeManaType(barState[3]), barState[4] == 1,
                maskHolder[0], snapHolder[0], isRemote);
        refreshView.run();

        root.addSyncValue(createIntSync("button_mask", isRemote, maskHolder[0], draft::mask,
                mask -> {
                    maskHolder[0] = mask;
                    refreshView.run();
                }));
        root.addSyncValue(createIntSync("left_mana", isRemote, barState[0], table::getLeftMana, value -> {
            barState[0] = value;
            refreshView.run();
        }));
        root.addSyncValue(createIntSync("right_mana", isRemote, barState[1], table::getRightMana, value -> {
            barState[1] = value;
            refreshView.run();
        }));
        root.addSyncValue(createIntSync("mana_capacity", isRemote, barState[2], table::getManaCapacity, cap -> {
            barState[2] = Math.max(1, cap);
            refreshView.run();
        }));
        root.addSyncValue(createIntSync("mana_type", isRemote, barState[3],
                () -> manaTypeCode(table.getStoredAttribute(), player), type -> {
                    barState[3] = type;
                    refreshView.run();
                }));
        root.addSyncValue(createIntSync("fourth_known", isRemote, barState[4],
                () -> FourthState.isKnown(player) ? 1 : 0, known -> {
                    barState[4] = known;
                    refreshView.run();
                }));
        root.addSyncValue(createStringSync("etching_state", isRemote, encodeTableSnapshot(table, player),
                () -> encodeTableSnapshot(table, player),
                encoded -> {
                    snapHolder[0] = EtchingData.ClientSnapshot.decode(encoded);
                    refreshView.run();
                }));

        return new ModularUI(UI.of(root), player);
    }

    private static int manaTypeCode(@Nullable ManaAttribute attr, Player player) {
        if (attr == ManaAttribute.MANA4 && !FourthState.isKnown(player)) return -1;
        return attr == null ? -1 : attr.ordinal();
    }

    @Nullable
    private static ManaAttribute decodeManaType(int code) {
        final ManaAttribute[] values = ManaAttribute.values();
        return (code >= 0 && code < values.length) ? values[code] : null;
    }

    private static String encodeTableSnapshot(TableEntity table, Player player) {
        if (FourthState.isFourthStateItem(table.getTargetStack()) && !FourthState.isKnown(player))
            return EtchingData.encodeClientSnapshot(net.minecraft.world.item.ItemStack.EMPTY, table.getLeftCrystalCount(), false);
        return EtchingData.encodeClientSnapshot(
                table.getTargetStack(), table.getLeftCrystalCount(), table.hasBoundTank());
    }

    private static boolean withinReach(ServerPlayer player, BlockPos pos) {
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    private static void updateAllViews(ManaBarView leftBar, ManaBarView rightBar,
                                       Button[] buttons, UIElement[] iconOverlays, Label[] badges, List<LinkView> links,
                                       Button refreshBtn, Button confirmBtn,
                                       int leftMana, int rightMana, int manaCapacity,
                                       @Nullable ManaAttribute manaAttr, boolean fourthKnown,
                                       int mask, EtchingData.ClientSnapshot snap, boolean isRemote) {
        leftBar.update(leftMana, manaCapacity, manaAttr, fourthKnown, snap.tankBound());
        rightBar.update(rightMana, manaCapacity, manaAttr, fourthKnown, snap.tankBound());

        final boolean activeBoard = snap.hasBoard();
        final int totalMana = leftMana + rightMana;
        final Component progressLine = buildStageProgressLine(snap.used(), snap.maxOpportunities());

        for (int i = 0; i < buttons.length; i++) {
            final boolean pressed = activeBoard && ((mask & (1 << i)) != 0);
            final String id = activeBoard && i < snap.boardIds().length ? snap.boardIds()[i] : "";
            final EtchingInscription ins = id.isEmpty() ? null : EtchingRegistry.get(id);
            final Button btn = buttons[i];
            final UIElement icon = iconOverlays[i];
            if (isRemote) btn.setVisible(!activeBoard || ins != null);
            applyGridButtonVisual(btn, pressed, ins != null);
            int rank = InscriptionRanks.rank(id);
            badges[i].setVisible(rank > 0);
            if (rank > 0) badges[i].setText(InscriptionRanks.badge(rank));
            if (ins != null) {
                icon.getStyle().backgroundTexture(iconForPolarity(ins.polarity()));
                icon.setVisible(true);
                final List<Component> tips = new ArrayList<>(4);
                tips.add(ins.displayName().append(Component.literal(" "))
                        .append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY))
                        .append(ins.polarity().label())
                        .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY)));
                tips.add(ins.description());
                tips.add(Component.translatable(pressed
                        ? "gui.thekerllos.etching_table.slot_selected"
                        : "gui.thekerllos.etching_table.slot_click_hint").withStyle(ChatFormatting.GRAY));
                tips.add(progressLine.copy().withStyle(ChatFormatting.DARK_GRAY));
                btn.getStyle().tooltips(tips.toArray(Component[]::new));
            } else {
                icon.setVisible(false);
                if (snap.hasTarget() && snap.used() >= snap.maxOpportunities()) {
                    btn.getStyle().tooltips(Component.translatable("gui.thekerllos.etching_table.exhausted",
                            snap.used(), snap.maxOpportunities()).withStyle(ChatFormatting.RED));
                } else {
                    btn.getStyle().tooltips(Component.translatable("gui.thekerllos.etching_table.no_target")
                            .withStyle(ChatFormatting.GRAY));
                }
            }
        }

        for (final LinkView link : links) {
            final boolean lit = activeBoard
                    && ((mask & (1 << link.a)) != 0)
                    && ((mask & (1 << link.b)) != 0);
            link.element.setVisible(lit);
        }

        // 左下刷新按钮状态与悬停说明。
        final boolean canRefresh = activeBoard
                && snap.leftCrystalCount() >= EtchingData.REFRESH_CRYSTAL_COST
                && totalMana >= EtchingData.REFRESH_MANA_COST;
        applyActionButtonVisual(refreshBtn, REFRESH_UP, REFRESH_HOVER, REFRESH_DISABLED, canRefresh);
        final List<Component> refreshTips = new ArrayList<>(4);
        refreshTips.add(Component.translatable("gui.thekerllos.etching_table.refresh_title")
                .withStyle(ChatFormatting.GOLD));
        refreshTips.add(Component.translatable("gui.thekerllos.etching_table.refresh_cost",
                EtchingData.REFRESH_CRYSTAL_COST, EtchingData.REFRESH_MANA_COST).withStyle(ChatFormatting.GRAY));
        if (!snap.hasTarget()) {
            refreshTips.add(Component.translatable("gui.thekerllos.etching_table.no_target").withStyle(ChatFormatting.RED));
        } else if (snap.used() >= snap.maxOpportunities()) {
            refreshTips.add(Component.translatable("gui.thekerllos.etching_table.exhausted",
                    snap.used(), snap.maxOpportunities()).withStyle(ChatFormatting.RED));
        } else {
            if (snap.leftCrystalCount() < EtchingData.REFRESH_CRYSTAL_COST) {
                refreshTips.add(Component.translatable("gui.thekerllos.etching_table.need_crystal",
                        EtchingData.REFRESH_CRYSTAL_COST).withStyle(ChatFormatting.RED));
            }
            if (totalMana < EtchingData.REFRESH_MANA_COST) {
                refreshTips.add(Component.translatable("gui.thekerllos.etching_table.need_mana",
                        EtchingData.REFRESH_MANA_COST).withStyle(ChatFormatting.RED));
            }
        }
        refreshBtn.getStyle().tooltips(refreshTips.toArray(Component[]::new));

        // 右下确认蚀刻按钮状态与动态预览。
        final int selectedCount = activeBoard ? Integer.bitCount(mask & 0xFFFF) : 0;
        var quote = activeBoard ? EtchingData.quote(snap.boardIds(), mask) : null;
        final boolean validSel = quote != null;
        final int crystalCost = validSel ? quote.crystals() : 0;
        final int manaCost = validSel ? quote.total() : 0;
        final boolean canConfirm = validSel
                && snap.leftCrystalCount() >= crystalCost
                && totalMana >= manaCost;
        applyActionButtonVisual(confirmBtn, CONFIRM_UP, CONFIRM_HOVER, CONFIRM_DISABLED, canConfirm);

        final List<Component> confirmTips = new ArrayList<>(6);
        confirmTips.add(Component.translatable("gui.thekerllos.etching_table.confirm_title")
                .withStyle(ChatFormatting.GOLD));
        if (!snap.hasTarget()) {
            confirmTips.add(Component.translatable("gui.thekerllos.etching_table.no_target").withStyle(ChatFormatting.RED));
        } else if (snap.used() >= snap.maxOpportunities()) {
            confirmTips.add(Component.translatable("gui.thekerllos.etching_table.exhausted",
                    snap.used(), snap.maxOpportunities()).withStyle(ChatFormatting.RED));
        } else {
            confirmTips.add(progressLine.copy().withStyle(ChatFormatting.GRAY));
            confirmTips.add(Component.translatable("gui.thekerllos.etching_table.confirm_selected", selectedCount)
                    .withStyle(validSel ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
            if (validSel) {
                final MutableComponent names = Component.empty();
                var preview = new ArrayList<>(java.util.Arrays.asList(snap.appliedIds()));
                var selected = new java.util.HashSet<String>();
                boolean first = true;
                for (int i = 0; i < EtchingData.BOARD_SIZE; i++) {
                    if ((mask & (1 << i)) != 0) {
                        final EtchingInscription ins = EtchingRegistry.get(snap.boardIds()[i]);
                        if (ins != null) {
                            if (!first) names.append(Component.literal("、").withStyle(ChatFormatting.DARK_GRAY));
                            names.append(ins.displayName());
                            preview.add(ins.id());
                            selected.add(InscriptionRanks.version(ins.id()) + ":" + InscriptionRanks.base(ins.id()));
                            first = false;
                        }
                    }
                }
                confirmTips.add(Component.translatable("gui.thekerllos.etching_table.confirm_preview", names)
                        .withStyle(ChatFormatting.GRAY));
                for (var group : InscriptionRanks.groups(preview)) {
                    if (group.members().size() > 1
                            && selected.contains(group.version() + ":" + group.base())) {
                        confirmTips.add(Component.literal("→ ").append(group.line()));
                    }
                }
                confirmTips.add(Component.translatable("gui.thekerllos.etching_table.breakdown",
                        quote.base(), quote.surcharge()).withStyle(ChatFormatting.GRAY));
                confirmTips.add(Component.translatable("gui.thekerllos.etching_table.confirm_cost",
                        crystalCost, manaCost).withStyle(ChatFormatting.GRAY));
                confirmTips.add(Component.translatable("gui.thekerllos.etching_table.balance",
                        snap.leftCrystalCount(), totalMana, manaCapacity * 2).withStyle(ChatFormatting.AQUA));
                if (snap.leftCrystalCount() < crystalCost) {
                    confirmTips.add(Component.translatable("gui.thekerllos.etching_table.need_crystal", crystalCost)
                            .withStyle(ChatFormatting.RED));
                }
                if (manaCapacity * 2 < manaCost) {
                    confirmTips.add(Component.translatable("gui.thekerllos.etching_table.need_capacity",
                            manaCost).withStyle(ChatFormatting.RED));
                } else if (totalMana < manaCost) {
                    confirmTips.add(Component.translatable("gui.thekerllos.etching_table.need_mana", manaCost)
                            .withStyle(ChatFormatting.RED));
                }
            } else {
                confirmTips.add(Component.translatable("gui.thekerllos.etching_table.need_selection")
                        .withStyle(ChatFormatting.RED));
            }
        }
        confirmBtn.getStyle().tooltips(confirmTips.toArray(Component[]::new));
    }

    private static MutableComponent buildStageProgressLine(final int used, final int maxOpportunities) {
        final String stage = EtchingData.stageLabel(used, maxOpportunities);
        if (stage.isEmpty()) {
            return Component.translatable("gui.thekerllos.etching_table.unetched_status", used, maxOpportunities);
        }
        return Component.translatable("gui.thekerllos.etching_table.stage_status", stage, used, maxOpportunities);
    }

    private static IGuiTexture iconForPolarity(EtchingInscription.Polarity polarity) {
        return switch (polarity) {
            case POSITIVE -> ICON_POSITIVE;
            case NEGATIVE -> ICON_NEGATIVE;
            case TRADEOFF -> ICON_TRADEOFF;
        };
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

    private static void applyGridButtonVisual(Button button, boolean pressed, boolean interactive) {
        final IGuiTexture base = pressed ? BTN_PRESSED : BTN_UP;
        final IGuiTexture hover = pressed ? BTN_PRESSED : (interactive ? BTN_HOVER : BTN_UP);
        final IGuiTexture down = interactive ? BTN_PRESSED : BTN_UP;
        button.buttonStyle(style -> style
                .baseTexture(base)
                .hoverTexture(hover)
                .pressedTexture(down));
    }

    private static void applyActionButtonVisual(Button button, IGuiTexture up, IGuiTexture hover,
                                                IGuiTexture disabled, boolean enabled) {
        button.buttonStyle(style -> style
                .baseTexture(enabled ? up : disabled)
                .hoverTexture(enabled ? hover : disabled)
                .pressedTexture(enabled ? hover : disabled));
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

    private static SyncValue<String> createStringSync(String name, boolean isRemote, String initial,
                                                      java.util.function.Supplier<String> serverGetter,
                                                      java.util.function.Consumer<String> clientListener) {
        final SyncValue<String> sync = new SyncValue<>(name, String.class, initial);
        sync.setAcceptSync(isRemote);
        sync.setToSync(!isRemote);
        sync.setSyncStrategy(SyncStrategy.CHANGED_PERIODIC);
        if (!isRemote) {
            sync.setValueProvider(serverGetter);
        } else {
            sync.addListener(value -> clientListener.accept(value == null ? "" : value));
        }
        return sync;
    }

    private static ManaBarView createManaBar(UIElement root, int x) {
        final UIElement container = new UIElement().layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(x)
                .top(BAR_Y)
                .width(BAR_W)
                .height(BAR_H));
        container.getStyle().backgroundTexture(TRANSPARENT);

        final SpriteTexture[] bodies = {
                sprite("bar_anim_source", BAR_W, BAR_H),
                sprite("bar_anim_void", BAR_W, BAR_H),
                sprite("bar_anim_construct", BAR_W, BAR_H),
                sprite("bar_anim_fourth", BAR_W, BAR_H),
                sprite("bar_anim_neutral", BAR_W, BAR_H)
        };
        final SpriteTexture[] caps = {
                sprite("bar_cap_source", BAR_W, BAR_CAP_H),
                sprite("bar_cap_void", BAR_W, BAR_CAP_H),
                sprite("bar_cap_construct", BAR_W, BAR_CAP_H),
                sprite("bar_cap_fourth", BAR_W, BAR_CAP_H),
                sprite("bar_cap_neutral", BAR_W, BAR_CAP_H)
        };

        final UIElement fill = new UIElement().layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(BAR_H)
                .width(BAR_W)
                .height(0));
        fill.getStyle().backgroundTexture(bodies[4]);

        final UIElement cap = new UIElement().layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(0)
                .top(0)
                .width(BAR_W)
                .height(BAR_CAP_H));
        cap.getStyle().backgroundTexture(caps[4]);

        fill.addChild(cap);
        fill.setVisible(false);
        container.addChild(fill);
        root.addChild(container);
        return new ManaBarView(container, fill, cap, bodies, caps);
    }

    private record LinkView(int a, int b, UIElement element) {
    }

    private static final class ManaBarView {
        private static final int INDEX_NEUTRAL = 4;

        private final UIElement container;
        private final UIElement fill;
        private final UIElement cap;
        private final SpriteTexture[] bodies;
        private final SpriteTexture[] caps;

        private int activeIndex = INDEX_NEUTRAL;
        private int lastTopY = BAR_H;
        private int lastFillH = 0;
        private int currentFrame = 0;

        private ManaBarView(UIElement container, UIElement fill, UIElement cap,
                            SpriteTexture[] bodies, SpriteTexture[] caps) {
            this.container = container;
            this.fill = fill;
            this.cap = cap;
            this.bodies = bodies;
            this.caps = caps;
        }

        private void update(int current, int capacity, @Nullable ManaAttribute attr,
                            boolean fourthKnown, boolean tankBound) {
            final int safeCap = Math.max(1, capacity);
            final int safeCur = Math.max(0, Math.min(current, safeCap));
            final int themeIdx;
            if (attr == null || (attr == ManaAttribute.MANA4 && !fourthKnown)) {
                themeIdx = INDEX_NEUTRAL;
            } else {
                themeIdx = attr.ordinal();
            }
            activeIndex = themeIdx;
            fill.getStyle().backgroundTexture(bodies[themeIdx]);
            cap.getStyle().backgroundTexture(caps[themeIdx]);

            if (safeCur <= 0) {
                lastFillH = 0;
                lastTopY = BAR_H;
                fill.setVisible(false);
            } else {
                final int fillH = Math.max(2, Math.round(BAR_H * (safeCur / (float) safeCap)));
                final int topY = BAR_H - fillH;
                lastFillH = fillH;
                lastTopY = topY;
                bodies[themeIdx].setSprite(currentFrame * BAR_W, topY, BAR_W, fillH);
                fill.layout(layout -> layout.top(topY).height(fillH));
                cap.setVisible(fillH >= BAR_CAP_H);
                fill.setVisible(true);
            }

            final Component mainLine = buildTooltipLine(safeCur, safeCap, attr, fourthKnown);
            if (tankBound) {
                container.getStyle().tooltips(mainLine,
                        Component.translatable("gui.thekerllos.etching_table.mana_bound")
                                .withStyle(ChatFormatting.AQUA));
            } else {
                container.getStyle().tooltips(mainLine);
            }
        }

        private void applyFrame(int frame) {
            if (frame == currentFrame) {
                return;
            }
            currentFrame = frame;
            if (lastFillH <= 0) {
                return;
            }
            bodies[activeIndex].setSprite(frame * BAR_W, lastTopY, BAR_W, lastFillH);
        }

        private static Component buildTooltipLine(int current, int capacity,
                                                  @Nullable ManaAttribute attr, boolean fourthKnown) {
            if (current <= 0) {
                return Component.translatable("gui.thekerllos.etching_table.mana_slot", current, capacity)
                        .withStyle(ChatFormatting.GRAY);
            }
            if (attr == null || (attr == ManaAttribute.MANA4 && !fourthKnown)) {
                return Component.literal("???")
                        .withStyle(ChatFormatting.OBFUSCATED, ChatFormatting.WHITE)
                        .append(Component.literal("：" + current + " / " + capacity)
                                .withStyle(style -> style.withObfuscated(false).withColor(ChatFormatting.GRAY)));
            }
            final int rgb = attr == ManaAttribute.MANA2 ? 0x5E6FC9 : ManaTooltipText.colorOf(attr.ordinal());
            return Component.literal(attr.displayName())
                    .withStyle(style -> style.withColor(TextColor.fromRgb(rgb)))
                    .append(Component.literal("：" + current + " / " + capacity)
                            .withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class Ldlib2EtchingTableBlock extends EtchingTableBlock
            implements BlockUIMenuType.BlockUI {
        private Ldlib2EtchingTableBlock(BlockBehaviour.Properties properties) {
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
        @Nullable
        private ManaBarView leftBar;
        @Nullable
        private ManaBarView rightBar;

        private BoundUIHolder(BlockUIMenuType.BlockUI blockUI, Player player, BlockPos pos,
                              BlockState blockState, TableEntity openedBe) {
            super(blockUI, player, pos, blockState);
            this.openedLevel = player.level();
            this.openedBe = openedBe;
        }

        private void attachClientBars(ManaBarView left, ManaBarView right) {
            this.leftBar = left;
            this.rightBar = right;
        }

        private void updateBars(int frame) {
            if (leftBar != null) {
                leftBar.applyFrame(frame);
            }
            if (rightBar != null) {
                rightBar.applyFrame(frame);
            }
        }
    }
}
