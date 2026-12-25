// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.fml.ModList;

/**
 * 萤红结晶砂轮方块：水平朝向，具备原版砂轮全部功能与「武器 + 占位洗净物 → 洗净全部刻印」重铸功能。
 */
public class RedglowCrystalGrindstoneBlock extends HorizontalDirectionalBlock {
    private static final VoxelShape SHAPE_NS = Shapes.or(
            box(1, 0, 4, 5, 2, 12),
            box(11, 0, 4, 15, 2, 12),
            box(5, 0, 6, 11, 1, 10),
            box(2, 2, 6, 4, 7, 10),
            box(12, 2, 6, 14, 7, 10),
            box(2, 7, 5, 4, 13, 11),
            box(12, 7, 5, 14, 13, 11),
            box(1, 9, 7, 2, 11, 9),
            box(14, 9, 7, 15, 11, 9),
            box(4, 4, 2, 12, 16, 14));

    private static final VoxelShape SHAPE_EW = Shapes.or(
            box(4, 0, 1, 12, 2, 5),
            box(4, 0, 11, 12, 2, 15),
            box(6, 0, 5, 10, 1, 11),
            box(6, 2, 2, 10, 7, 4),
            box(6, 2, 12, 10, 7, 14),
            box(5, 7, 2, 11, 13, 4),
            box(5, 7, 12, 11, 13, 14),
            box(7, 9, 1, 9, 11, 2),
            box(7, 9, 14, 9, 11, 15),
            box(2, 4, 4, 14, 16, 12));

    public RedglowCrystalGrindstoneBlock(final Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        final Direction dir = state.getValue(FACING);
        return (dir == Direction.EAST || dir == Direction.WEST) ? SHAPE_EW : SHAPE_NS;
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!ModList.get().isLoaded("ldlib2")) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        RedglowCrystalGrindstoneGuiBridge.open(serverPlayer, pos);
        return InteractionResult.sidedSuccess(false);
    }
}
