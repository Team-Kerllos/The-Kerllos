// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 虚无献祭台：十字铁砧 + 四向桌布。
 * 碰撞 = 12×12 底座柱身 + y 0.625..1.0 的十字横臂，两者的并集，
 * 与可见几何对齐；横臂以下四角留空，可以贴近。
 */
public class VoidSacrificeAltarBlock extends Block {
    /** 底座与柱身：12×12 的竖柱。 */
    private static final VoxelShape BODY = Shapes.box(
            2.0d / 16.0d, 0.0d, 2.0d / 16.0d,
            14.0d / 16.0d, 1.0d, 14.0d / 16.0d);
    /** 十字横臂：上下（z 3..13 拉满 x）与左右（x 3..13 拉满 z）两片，高 10/16..1。 */
    private static final VoxelShape ARMS = Shapes.or(
            Shapes.box(0.0d, 10.0d / 16.0d, 3.0d / 16.0d, 1.0d, 1.0d, 13.0d / 16.0d),
            Shapes.box(3.0d / 16.0d, 10.0d / 16.0d, 0.0d, 13.0d / 16.0d, 1.0d, 1.0d));
    private static final VoxelShape SHAPE = Shapes.join(BODY, ARMS, BooleanOp.OR);

    public VoidSacrificeAltarBlock(final Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final CollisionContext context) {
        return SHAPE;
    }
}
