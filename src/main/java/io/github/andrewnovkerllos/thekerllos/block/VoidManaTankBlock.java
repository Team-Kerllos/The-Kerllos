// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 虚无魔力储罐：只能存放虚无魔力（mana2），容量 1000 mB。
 * 碰撞箱是紧贴模型外形的长方体外壳。
 */
public class VoidManaTankBlock extends BaseEntityBlock {
    /** Collision hugs the 12x12x15 model shell (x/z 2..14, y 0..15). */
    private static final VoxelShape SHAPE = Shapes.box(
            2.0d / 16.0d, 0.0d, 2.0d / 16.0d,
            14.0d / 16.0d, 15.0d / 16.0d, 14.0d / 16.0d);

    public VoidManaTankBlock(final Properties properties) {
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
        return new VoidManaTankBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof VoidManaTankBlockEntity tank)) {
            return InteractionResult.PASS;
        }
        if (net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(player, hand, tank)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }
}
