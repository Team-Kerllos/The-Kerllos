// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import com.lowdragmc.lowdraglib2.gui.factory.BlockUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.TaffyPosition;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 萤红结晶砂轮 LDLib2 GUI（176×166，与蚀刻台同款黄铜/暗蓝风格，3 砂轮槽 + 36 背包槽 = 39 槽）。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class RedglowCrystalGrindstoneGuiBridge implements BlockUIMenuType.BlockUI {
    private static final int PANEL_W = 176;
    private static final int PANEL_H = 166;
    private static final int TITLE_X = 8;
    private static final int TITLE_Y = 5;
    private static final int TITLE_COLOR = 0xFF3F2210;

    private static final int INPUT_X = 48;
    private static final int INPUT_TOP_Y = 22;
    private static final int INPUT_BOTTOM_Y = 46;
    private static final int OUTPUT_X = 116;
    private static final int OUTPUT_Y = 34;

    private static final int SLOT_SIZE = 18;
    private static final int INV_X = 7;
    private static final int INV_Y = 85;
    private static final int HOTBAR_Y = 143;

    private static final IGuiTexture TRANSPARENT = new ColorRectTexture(0x00000000);
    private static final SpriteTexture PANEL = SpriteTexture.of(
            new ResourceLocation(TheKerllos.MODID, "textures/gui/redglow_grindstone/panel.png"))
            .setSprite(0, 0, PANEL_W, PANEL_H);

    private static final RedglowCrystalGrindstoneGuiBridge INSTANCE = new RedglowCrystalGrindstoneGuiBridge();

    private RedglowCrystalGrindstoneGuiBridge() {
    }

    public static Block createBlock(final BlockBehaviour.Properties properties) {
        return new Ldlib2GrindstoneBlock(properties);
    }

    public static void open(final ServerPlayer player, final BlockPos pos) {
        BlockUIMenuType.openUI(player, pos);
    }

    public static boolean isGrindstoneMenu(final AbstractContainerMenu menu) {
        return menu instanceof ModularUIContainerMenu modularMenu
                && modularMenu.uiHolder instanceof GrindstoneUIHolder;
    }

    @SubscribeEvent
    public static void onContainerClose(final PlayerContainerEvent.Close event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (event.getContainer() instanceof ModularUIContainerMenu modularMenu
                && modularMenu.uiHolder instanceof GrindstoneUIHolder holder) {
            holder.returnInputs(event.getEntity());
        }
    }

    @Override
    public BlockUIMenuType.BlockUIHolder createUIHolder(final Player player, final BlockPos pos,
                                                        final BlockState state) {
        return new GrindstoneUIHolder(this, player, pos, state);
    }

    @Override
    public boolean stillValid(final BlockUIMenuType.BlockUIHolder holder) {
        final Level level = holder.player.level();
        if (!level.isLoaded(holder.pos)
                || !holder.blockState.is(level.getBlockState(holder.pos).getBlock())) {
            return false;
        }
        return holder.player.distanceToSqr(
                holder.pos.getX() + 0.5D, holder.pos.getY() + 0.5D, holder.pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public ModularUI createUI(final BlockUIMenuType.BlockUIHolder holder) {
        final GrindstoneUIHolder gsHolder = holder instanceof GrindstoneUIHolder g
                ? g : new GrindstoneUIHolder(this, holder.player, holder.pos, holder.blockState);
        final UIElement root = new UIElement().layout(layout -> layout.width(PANEL_W).height(PANEL_H));
        root.getStyle().backgroundTexture(PANEL);

        final Label title = new Label();
        title.setText(Component.translatable("gui.thekerllos.redglow_crystal_grindstone"));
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

        final SimpleContainer inputs = gsHolder.inputs;
        final ResultContainer result = gsHolder.result;
        final Runnable recompute = gsHolder::recompute;

        // 上输入槽
        addCustomSlot(root, new Slot(inputs, 0, 0, 0) {
            @Override
            public void setChanged() {
                super.setChanged();
                recompute.run();
            }
        }, INPUT_X, INPUT_TOP_Y);

        // 下输入槽
        addCustomSlot(root, new Slot(inputs, 1, 0, 0) {
            @Override
            public void setChanged() {
                super.setChanged();
                recompute.run();
            }
        }, INPUT_X, INPUT_BOTTOM_Y);

        // 输出槽（只出不进；取出时消耗对应输入、掉落经验并播放砂轮音效）
        addCustomSlot(root, new Slot(result, 0, 0, 0) {
            @Override
            public boolean mayPlace(final ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(final Player taker, final ItemStack taken) {
                final RedglowGrindstoneLogic.Outcome outcome = gsHolder.currentOutcome;
                if (!taker.level().isClientSide && !outcome.isEmpty()) {
                    if (outcome.consumeTop() > 0) {
                        inputs.removeItem(0, outcome.consumeTop());
                    }
                    if (outcome.consumeBottom() > 0) {
                        inputs.removeItem(1, outcome.consumeBottom());
                    }
                    if (outcome.experience() > 0 && taker.level() instanceof ServerLevel serverLevel) {
                        final int xp = RedglowGrindstoneLogic.rollExperience(
                                outcome.experience(), serverLevel.random);
                        if (xp > 0) {
                            ExperienceOrb.award(serverLevel, Vec3.atCenterOf(gsHolder.pos), xp);
                        }
                    }
                    taker.level().playSound(null, gsHolder.pos, SoundEvents.GRINDSTONE_USE,
                            SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                recompute.run();
                super.onTake(taker, taken);
            }
        }, OUTPUT_X, OUTPUT_Y);

        // 玩家背包 3×9
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addCustomSlot(root, new Slot(holder.player.getInventory(), 9 + r * 9 + c, 0, 0),
                        INV_X + c * SLOT_SIZE, INV_Y + r * SLOT_SIZE);
            }
        }
        // 玩家快捷栏 1×9
        for (int c = 0; c < 9; c++) {
            addCustomSlot(root, new Slot(holder.player.getInventory(), c, 0, 0),
                    INV_X + c * SLOT_SIZE, HOTBAR_Y);
        }

        return new ModularUI(UI.of(root), holder.player);
    }

    private static void addCustomSlot(final UIElement root, final Slot slot, final int x, final int y) {
        final ItemSlot uiSlot = new ItemSlot().bind(slot);
        uiSlot.layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(x)
                .top(y)
                .width(SLOT_SIZE)
                .height(SLOT_SIZE));
        uiSlot.getStyle().backgroundTexture(TRANSPARENT);
        root.addChild(uiSlot);
    }

    private static final class Ldlib2GrindstoneBlock extends RedglowCrystalGrindstoneBlock
            implements BlockUIMenuType.BlockUI {
        private Ldlib2GrindstoneBlock(final BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public ModularUI createUI(final BlockUIMenuType.BlockUIHolder holder) {
            return INSTANCE.createUI(holder);
        }

        @Override
        public BlockUIMenuType.BlockUIHolder createUIHolder(final Player player, final BlockPos pos,
                                                            final BlockState state) {
            return INSTANCE.createUIHolder(player, pos, state);
        }

        @Override
        public boolean stillValid(final BlockUIMenuType.BlockUIHolder holder) {
            return INSTANCE.stillValid(holder);
        }
    }

    private static final class GrindstoneUIHolder extends BlockUIMenuType.BlockUIHolder {
        private final SimpleContainer inputs;
        private final ResultContainer result = new ResultContainer();
        private RedglowGrindstoneLogic.Outcome currentOutcome = RedglowGrindstoneLogic.Outcome.EMPTY;

        private GrindstoneUIHolder(final BlockUIMenuType.BlockUI blockUI, final Player player,
                                   final BlockPos pos, final BlockState blockState) {
            super(blockUI, player, pos, blockState);
            this.inputs = new SimpleContainer(2) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    recompute();
                }
            };
        }

        private void recompute() {
            currentOutcome = RedglowGrindstoneLogic.compute(inputs.getItem(0), inputs.getItem(1));
            result.setItem(0, currentOutcome.output().copy());
        }

        private void returnInputs(final Player player) {
            for (int i = 0; i < inputs.getContainerSize(); i++) {
                final ItemStack stack = inputs.removeItemNoUpdate(i);
                if (!stack.isEmpty()) {
                    if (!player.isAlive() || (player instanceof ServerPlayer sp && sp.hasDisconnected())) {
                        player.drop(stack, false);
                    } else {
                        player.getInventory().placeItemBackInInventory(stack);
                    }
                }
            }
            result.setItem(0, ItemStack.EMPTY);
            currentOutcome = RedglowGrindstoneLogic.Outcome.EMPTY;
        }
    }
}
