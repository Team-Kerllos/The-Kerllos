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
 * 碰撞按模型底座的 12×12 外沿（2/16..14/16）贴合，高度取整格，避免方块四角摸到空气。
 */
public class VoidSacrificeAltarBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.box(
            2.0d / 16.0d, 0.0d, 2.0d / 16.0d,
            14.0d / 16.0d, 1.0d, 14.0d / 16.0d);

    public VoidSacrificeAltarBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return SHAPE;
    }
}
