// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 本源仪式台直接打开独立的 21 槽界面。
 * 虚无仪式台：虚无仪式阵多方块结构成型后，右键打开 17 槽界面（中央 3×3 九宫格可交互，
 * 外圈 8 格只读显示结构内对应 8 座虚无仪式基座上的物品）；未成型时提示缺失位置并拒绝打开 GUI。
 * 外观使用 blockbench/虚无仪式台.bbmodel 导出的方块模型（虚无主题桌布 + 金边 + 顶面符文）。
 * 碰撞箱与原版附魔台一致：0,0,0 → 16,12,16（高 12/16）。
 *
 * <p>本类不引用任何 LDLib2 类型：GUI 在 {@link DemoGuiBridge} 中构建，仅在实例装有
 * ldlib2 且满足对应开启条件时通过 {@link #use} 触发，未安装时方块照常放置/挖掘。</p>
 */
public class DemoCraftingBlock extends Block implements EntityBlock {
    /** 原版附魔台的碰撞箱（模型高 12/16）。 */
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 12.0D, 16.0D);

    public DemoCraftingBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        final boolean source = state.is(DemoRegistry.SOURCE_TABLE.get());
        if (level.isClientSide) {
            if (!source && !VoidRitualArrayMultiblock.isFormed(level, pos)) {
                return InteractionResult.CONSUME;
            }
            return ModList.get().isLoaded("ldlib2")
                    ? InteractionResult.sidedSuccess(true)
                    : InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)
                || DemoCraftingBlockEntity.at(level, pos) == null) {
            return InteractionResult.PASS;
        }
        if (!source) {
            final VoidRitualArrayMultiblock.CheckResult check = VoidRitualArrayMultiblock.check(level, pos);
            if (!check.formed()) {
                serverPlayer.displayClientMessage(check.failureMessage(), true);
                return InteractionResult.CONSUME;
            }
        }
        if (!ModList.get().isLoaded("ldlib2")) {
            return InteractionResult.PASS;
        }
        DemoGuiBridge.open(serverPlayer, pos);
        return InteractionResult.sidedSuccess(false);
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos,
                         final BlockState newState, final boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos) instanceof DemoCraftingBlockEntity demo) {
            final ItemStackHandler items = demo.getItems();
            for (int i = 0; i < items.getSlots(); i++) {
                final ItemStack stack = items.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    items.setStackInSlot(i, ItemStack.EMPTY);
                    Block.popResource(level, pos, stack);
                }
            }
            demo.dropPendingLegacyDrops(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new DemoCraftingBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(final Level level, final BlockState state,
                                                                  final BlockEntityType<T> type) {
        if (level.isClientSide && type == DemoRegistry.DEMO_BLOCK_ENTITY.get()) {
            return (BlockEntityTicker<T>) (BlockEntityTicker<DemoCraftingBlockEntity>) DemoCraftingBlockEntity::clientTick;
        }
        return null;
    }
}
