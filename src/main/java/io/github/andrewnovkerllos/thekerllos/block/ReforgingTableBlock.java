// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ReforgingTableBlock extends BaseEntityBlock {
    // 四款共用底座、柱脚、撑杆、柱帽和台面。中央光球没有碰撞。
    private static final VoxelShape SHAPE = Shapes.or(
            box(4, 0, 4, 12, 3, 12), box(4, 10, 4, 12, 11, 12), box(1, 11, 1, 15, 13, 15),
            cross(0, 3), cross(9, 11),
            box(6, 3, 2, 10, 9, 4), box(6, 3, 12, 10, 9, 14),
            box(2, 3, 6, 4, 9, 10), box(12, 3, 6, 14, 9, 10));

    private static VoxelShape cross(int bottom, int top) {
        return Shapes.or(box(5, bottom, 1, 11, top, 4), box(5, bottom, 12, 11, top, 15),
                box(1, bottom, 5, 4, top, 11), box(12, bottom, 5, 15, top, 11));
    }

    public ReforgingTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TableEntity(pos, state);
    }

    /** 仅供客户端定位光球，无物品栏、计时器或额外存档。 */
    public static final class TableEntity extends BlockEntity {
        public TableEntity(BlockPos pos, BlockState state) {
            super(TheKerllos.REFORGING_TABLE_BE.get(), pos, state);
        }
    }
}
