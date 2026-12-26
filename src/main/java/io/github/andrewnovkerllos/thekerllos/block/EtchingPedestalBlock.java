// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.etching.EtchingCrystalLinkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 蚀刻基座方块：与蚀刻台同源暗靛金属与黄铜镶边工艺。
 * 聚魔水晶只有直接以方块形式放置于蚀刻基座正上方时，才会被 9×9 范围内的蚀刻台识别并建立有效链接。
 */
public final class EtchingPedestalBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(
            box(2, 0, 2, 14, 2, 14),
            box(5, 0, 1, 11, 3, 4),
            box(5, 0, 12, 11, 3, 15),
            box(1, 0, 5, 4, 3, 11),
            box(12, 0, 5, 15, 3, 11),
            box(4, 2, 4, 12, 12, 12),
            box(3, 12, 3, 13, 13, 13),
            box(1, 13, 1, 15, 15, 15),
            box(1, 15, 1, 4, 16, 4),
            box(12, 15, 1, 15, 16, 4),
            box(1, 15, 12, 4, 16, 15),
            box(12, 15, 12, 15, 16, 15));

    public EtchingPedestalBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void onPlace(final BlockState state, final Level level, final BlockPos pos,
                        final BlockState oldState, final boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock()) && level instanceof ServerLevel serverLevel) {
            EtchingCrystalLinkManager.onCrystalOrPedestalChanged(serverLevel, pos.above());
        }
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos,
                         final BlockState newState, final boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            EtchingCrystalLinkManager.onCrystalOrPedestalChanged(serverLevel, pos.above());
        }
    }
}
