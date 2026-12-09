// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 虚无献祭台：十字铁砧 + 四向桌布，台面可放一件献祭物。
 * 碰撞贴合模型：底座 12×12（y0..4）、颈部 10×10（y4..5）→ 8×8（y5..10）、
 * y10..16 十字臂（中板 z 全宽 + 西/东臂 x 0..3、13..16），逐段取并集。
 */
public class VoidSacrificeAltarBlock extends BaseEntityBlock {
    private static final VoxelShape BASE = Shapes.box(
            2.0d / 16.0d, 0.0d, 2.0d / 16.0d,
            14.0d / 16.0d, 4.0d / 16.0d, 14.0d / 16.0d);
    private static final VoxelShape NECK = Shapes.box(
            3.0d / 16.0d, 4.0d / 16.0d, 3.0d / 16.0d,
            13.0d / 16.0d, 5.0d / 16.0d, 13.0d / 16.0d);
    private static final VoxelShape UPPER_NECK = Shapes.box(
            4.0d / 16.0d, 5.0d / 16.0d, 4.0d / 16.0d,
            12.0d / 16.0d, 10.0d / 16.0d, 12.0d / 16.0d);
    private static final VoxelShape ARM_SLAB = Shapes.box(
            3.0d / 16.0d, 10.0d / 16.0d, 0.0d,
            13.0d / 16.0d, 1.0d, 1.0d);
    private static final VoxelShape ARM_WEST = Shapes.box(
            0.0d, 10.0d / 16.0d, 3.0d / 16.0d,
            3.0d / 16.0d, 1.0d, 13.0d / 16.0d);
    private static final VoxelShape ARM_EAST = Shapes.box(
            13.0d / 16.0d, 10.0d / 16.0d, 3.0d / 16.0d,
            1.0d, 1.0d, 13.0d / 16.0d);
    private static final VoxelShape SHAPE = Shapes.or(BASE, NECK, UPPER_NECK, ARM_SLAB, ARM_WEST, ARM_EAST);

    public VoidSacrificeAltarBlock(final Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any());
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new VoidSacrificeAltarBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(final Level level, final BlockState state,
                                                                  final BlockEntityType<T> type) {
        return level.isClientSide
                ? createTickerHelper(type, TheKerllos.VOID_SACRIFICE_ALTAR_BE.get(),
                VoidSacrificeAltarBlockEntity::clientTick)
                : createTickerHelper(type, TheKerllos.VOID_SACRIFICE_ALTAR_BE.get(),
                VoidSacrificeAltarBlockEntity::serverTick);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof VoidSacrificeAltarBlockEntity altar)) {
            return InteractionResult.PASS;
        }
        final ItemStack inHand = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            // 多方块调试工具潜行右键用于直接搭建「虚无献祭法阵」，不取走献祭台物品。
            if (inHand.is(TheKerllos.MULTIBLOCK_DEBUG_TOOL.get())) {
                return InteractionResult.PASS;
            }
            // 潜行取下：空手进背包，手上有东西则丢在脚下。
            if (altar.getHeld().isEmpty()) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                final ItemStack removed = altar.getHeld();
                altar.setHeld(ItemStack.EMPTY);
                if (inHand.isEmpty()) {
                    if (!player.getInventory().add(removed)) {
                        player.drop(removed, false);
                    }
                } else {
                    player.drop(removed, false);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (altar.getHeld().isEmpty() && !inHand.isEmpty()) {
            if (!level.isClientSide) {
                altar.setHeld(inHand.copyWithCount(1));
                if (!player.getAbilities().instabuild) {
                    inHand.shrink(1);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos, final BlockState newState,
                         final boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof VoidSacrificeAltarBlockEntity altar
                && !altar.getHeld().isEmpty()) {
            Block.popResource(level, pos, altar.getHeld());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
