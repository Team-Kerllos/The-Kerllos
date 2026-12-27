// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 衍构装配阵专用静态造型方块（衍构装配台、衍构装配平台、衍构置物台），供多方块装配阵搭建与后续逻辑挂载。 */
public final class ConstructAssemblyBlocks {
    private ConstructAssemblyBlocks() {
    }

    public static final class ShapedBlock extends Block {
        private final VoxelShape shape;

        public ShapedBlock(final Properties properties, final VoxelShape shape) {
            super(properties);
            this.shape = shape;
        }

        @Override
        public VoxelShape getShape(final BlockState state, final BlockGetter level,
                                   final BlockPos pos, final CollisionContext context) {
            return shape;
        }
    }

    /** 衍构装配台：14/16 高满铺顶面 + 中心校准红晶。 */
    public static final VoxelShape TABLE_SHAPE = Shapes.or(
            Block.box(1, 0, 1, 15, 3, 15),
            Block.box(1, 3, 1, 15, 11, 15),
            Block.box(0, 11, 0, 16, 14, 16),
            Block.box(6, 14, 6, 10, 15, 10));

    /** 衍构装配平台：14/16 高与中央装配台无缝齐平。 */
    public static final VoxelShape PLATFORM_SHAPE = Shapes.or(
            Block.box(1, 0, 1, 15, 2, 15),
            Block.box(2, 2, 2, 14, 11, 14),
            Block.box(0, 11, 0, 16, 14, 16));

    /** 衍构置物台：15/16 高工业基座与四角黄铜短夹爪。 */
    public static final VoxelShape PEDESTAL_SHAPE = Shapes.or(
            Block.box(2, 0, 2, 14, 3, 14),
            Block.box(4, 3, 4, 12, 11, 12),
            Block.box(1, 11, 1, 15, 14, 15),
            Block.box(1, 14, 1, 4, 15, 4),
            Block.box(12, 14, 1, 15, 15, 4),
            Block.box(1, 14, 12, 4, 15, 15),
            Block.box(12, 14, 12, 15, 15, 15));
}
