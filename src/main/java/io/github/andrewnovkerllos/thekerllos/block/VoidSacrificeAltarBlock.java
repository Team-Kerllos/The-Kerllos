// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 虚无献祭台：十字铁砧 + 四向桌布。
 * 模型在水平方向铺满整格，碰撞按整格处理；桌布镂空部分靠 cutout 渲染层显示。
 */
public class VoidSacrificeAltarBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.block();

    public VoidSacrificeAltarBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return SHAPE;
    }
}
